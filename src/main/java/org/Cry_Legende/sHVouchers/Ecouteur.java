package org.Cry_Legende.sHVouchers;

import com.destroystokyo.paper.event.inventory.PrepareResultEvent;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.Crafter;
import org.bukkit.block.EnderChest;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Clic droit avec un bon, et les usages interdits d'un bon (recettes, enclume, alambic…). Tourne sur plusieurs fils
 * à la fois : rien n'est gardé ici, l'état vit dans le plugin (structures concurrentes, réglages remplacés d'un bloc).
 */
final class Ecouteur implements Listener {

    /** Usages que « interdit-dans » de config.yml peut fermer aux bons. */
    static final List<String> USAGES = List.of("fabrication", "enclume", "forge", "meule", "metier-a-tisser", "cartographie",
            "tailleur", "alambic");

    private final SHVouchers plugin;

    Ecouteur(SHVouchers plugin) {
        this.plugin = plugin;
    }

    /** Pas ignoreCancelled : un clic dans le vide arrive déjà annulé, et un bon s'utilise partout. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClic(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        EquipmentSlot main = event.getHand();
        if (main == null) return;
        ItemStack objet = event.getItem();
        SHVouchers.Reconnu reconnu = plugin.reconnaitre(objet);
        if (reconnu == null && !plugin.estBon(objet)) return;
        Player joueur = event.getPlayer();
        Clic clic = plugin.noterClic(joueur);
        if (pourConteneur(event)) {
            event.setUseItemInHand(Event.Result.DENY);
            return;
        }
        // Jamais posé ni utilisé comme l'objet du jeu (coffre de l'End, cloche, teinture…), même refusé
        event.setCancelled(true);
        // Bon dont le fichier n'est pas chargé : il ne sert à rien, mais ne redevient pas l'objet du jeu
        if (reconnu == null || clic == Clic.DOUBLE) return;
        if (reconnu.ancien()) plugin.remplacerEnMain(joueur, main, reconnu.bon());
        plugin.utiliser(joueur, main, reconnu.bon(), clic == Clic.MAINTENU);
    }

    /**
     * Coffre, tonneau, four, entonnoir, boîte de Shulker, coffre de l'End… sans s'accroupir : comme avec tout autre objet
     * en main, le clic est pour le bloc.
     */
    private static boolean pourConteneur(PlayerInteractEvent event) {
        Block bloc = event.getClickedBlock();
        if (bloc == null || event.getPlayer().isSneaking()) return false;
        BlockState etat = bloc.getState(false);
        return etat instanceof Container || etat instanceof EnderChest;
    }

    /** Ni cadre, ni support d'armure, ni mouton à teindre, ni allay : un bon reste dans la main. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClicEntite(PlayerInteractEntityEvent event) {
        ItemStack objet = event.getPlayer().getInventory().getItem(event.getHand());
        if (plugin.estBon(objet)) event.setCancelled(true);
    }

    /** Un distributeur lancerait une fiole de bon comme celle du jeu : le bon y reste. Un dropper le pose tel quel, lui peut. */
    @EventHandler(ignoreCancelled = true)
    public void onDistributeur(BlockDispenseEvent event) {
        if (event.getBlock().getType() == Material.DISPENSER && plugin.estBon(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDegats(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Firework fusee && fusee.getPersistentDataContainer().has(plugin.cleFeu())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.oublier(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ usages interdits

    @EventHandler
    public void onRecette(PrepareItemCraftEvent event) {
        if (!interdit("fabrication")) return;
        for (ItemStack objet : event.getInventory().getMatrix()) {
            if (plugin.estBon(objet)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFabricant(CrafterCraftEvent event) {
        if (!interdit("fabrication") || !(event.getBlock().getState(false) instanceof Crafter fabricant)) return;
        for (ItemStack objet : fabricant.getInventory().getContents()) {
            if (plugin.estBon(objet)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /** Enclume, table de forgeron, meule, métier à tisser, table de cartographie, tailleur de pierre. */
    @EventHandler
    public void onAtelier(PrepareResultEvent event) {
        String atelier = switch (event.getInventory().getType()) {
            case ANVIL -> "enclume";
            case SMITHING -> "forge";
            case GRINDSTONE -> "meule";
            case LOOM -> "metier-a-tisser";
            case CARTOGRAPHY -> "cartographie";
            case STONECUTTER -> "tailleur";
            default -> null;
        };
        if (atelier == null || !interdit(atelier)) return;
        for (ItemStack objet : event.getInventory().getContents()) {
            if (plugin.estBon(objet)) {
                event.setResult(null);
                return;
            }
        }
    }

    /** Alambic : un bon n'entre pas dans ses cases, ni à la main, ni par un entonnoir. */
    @EventHandler(ignoreCancelled = true)
    public void onClicAlambic(InventoryClickEvent event) {
        Inventory haut = event.getView().getTopInventory();
        if (haut.getType() != InventoryType.BREWING || !interdit("alambic")) return;
        ItemStack entrant = null;
        if (event.getClickedInventory() == haut) {
            InventoryAction action = event.getAction();
            if (action == InventoryAction.HOTBAR_SWAP && event.getHotbarButton() >= 0) {
                entrant = event.getWhoClicked().getInventory().getItem(event.getHotbarButton());
            } else if (event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND) {
                entrant = event.getWhoClicked().getInventory().getItemInOffHand();
            } else {
                entrant = event.getCursor();
            }
        } else if (event.isShiftClick()) {
            entrant = event.getCurrentItem();
        }
        if (plugin.estBon(entrant)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlisserAlambic(InventoryDragEvent event) {
        Inventory haut = event.getView().getTopInventory();
        if (haut.getType() != InventoryType.BREWING || !interdit("alambic") || !plugin.estBon(event.getOldCursor())) return;
        for (int case_ : event.getRawSlots()) {
            if (case_ < haut.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntonnoir(InventoryMoveItemEvent event) {
        if (event.getDestination().getType() == InventoryType.BREWING && interdit("alambic") && plugin.estBon(event.getItem())) {
            event.setCancelled(true);
        }
    }

    private boolean interdit(String usage) {
        return plugin.reglages().interdits().contains(usage);
    }
}
