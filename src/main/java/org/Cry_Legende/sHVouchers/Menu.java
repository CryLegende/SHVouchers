package org.Cry_Legende.sHVouchers;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Menu du staff pour prendre des bons : un clic gauche en donne un, un clic droit une pile. Les objets montrés sont des
 * aperçus sans la marque d'un bon : ils ne servent à rien hors du menu.
 */
final class Menu implements InventoryHolder {

    private static final int PAR_PAGE = 45;

    private final List<String> bons;
    private final int page;
    private Inventory inventaire;

    private Menu(List<String> bons, int page) {
        this.bons = bons;
        this.page = page;
    }

    @Override
    public Inventory getInventory() {
        return inventaire;
    }

    static void ouvrir(SHVouchers plugin, Player joueur, int page) {
        Reglages r = plugin.reglages();
        List<Bon> tous = new ArrayList<>(r.bons().values());
        int pages = Math.max(1, (tous.size() + PAR_PAGE - 1) / PAR_PAGE);
        int p = Math.clamp(page, 0, pages - 1);
        List<Bon> ici = tous.subList(Math.min(tous.size(), p * PAR_PAGE), Math.min(tous.size(), (p + 1) * PAR_PAGE));
        Menu menu = new Menu(ici.stream().map(Bon::id).toList(), p);
        int taille = pages > 1 ? 54 : Math.max(9, (ici.size() + 8) / 9 * 9);
        Component titre = plugin.texte(r.messages().getString("menu.titre", ""), "{page}", String.valueOf(p + 1),
                "{pages}", String.valueOf(pages));
        menu.inventaire = plugin.getServer().createInventory(menu, taille, titre);

        List<Component> aide = r.messages().getStringList("menu.aide").stream()
                .map(l -> plugin.texte(l).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)).toList();
        for (int i = 0; i < ici.size(); i++) {
            ItemStack apercu = ici.get(i).objet(1);
            apercu.editPersistentDataContainer(pdc -> pdc.remove(plugin.cleBon()));
            if (!aide.isEmpty()) {
                ItemLore lore = apercu.getData(DataComponentTypes.LORE);
                List<Component> lignes = new ArrayList<>(lore == null ? List.of() : lore.lines());
                lignes.addAll(aide);
                apercu.setData(DataComponentTypes.LORE, ItemLore.lore(lignes));
            }
            menu.inventaire.setItem(i, apercu);
        }
        if (p > 0) menu.inventaire.setItem(45, fleche(plugin, r.menuPagePrecedente(), "menu.page-precedente"));
        if (p < pages - 1) menu.inventaire.setItem(53, fleche(plugin, r.menuPageSuivante(), "menu.page-suivante"));
        joueur.openInventory(menu.inventaire);
    }

    private static ItemStack fleche(SHVouchers plugin, org.bukkit.Material materiau, String cle) {
        ItemStack objet = ItemStack.of(materiau);
        objet.setData(DataComponentTypes.CUSTOM_NAME, plugin.texte(plugin.reglages().messages().getString(cle, ""))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        return objet;
    }

    /** Ferme les menus ouverts (arrêt ou rechargement à chaud du plugin). */
    static void fermerTout(SHVouchers plugin) {
        for (Player joueur : plugin.getServer().getOnlinePlayers()) {
            if (joueur.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) joueur.closeInventory();
        }
    }

    static final class Ecouteur implements Listener {

        private final SHVouchers plugin;

        Ecouteur(SHVouchers plugin) {
            this.plugin = plugin;
        }

        @EventHandler
        public void onClic(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player joueur) || event.getClickedInventory() != menu.inventaire) return;
            Reglages r = plugin.reglages();
            int slot = event.getSlot();
            if (slot == 45 && menu.page > 0) {
                plugin.jouer(joueur, r.sonMenuPage());
                Menu.ouvrir(plugin, joueur, menu.page - 1);
                return;
            }
            if (slot == 53 && event.getCurrentItem() != null && !event.getCurrentItem().isEmpty()) {
                plugin.jouer(joueur, r.sonMenuPage());
                Menu.ouvrir(plugin, joueur, menu.page + 1);
                return;
            }
            if (slot >= menu.bons.size() || !joueur.hasPermission("shvouchers.admin.menu")) return;
            Bon bon = r.bons().get(menu.bons.get(slot).toLowerCase(java.util.Locale.ROOT));
            if (bon == null) return;
            int quantite = event.isRightClick() ? bon.modele().getMaxStackSize() : 1;
            plugin.donner(joueur, bon, quantite);
            plugin.jouer(joueur, r.sonMenuDon());
        }

        @EventHandler
        public void onGlisser(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
        }
    }
}
