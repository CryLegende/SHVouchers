package org.Cry_Legende.sHVouchers;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /shvouchers give|list|info|menu|reload, aussi sous /voucher et /vouchers : « voucher give &lt;bon&gt; &lt;quantité&gt;
 * &lt;joueur&gt; » est la forme qu'utilisent les box, les quêtes, les menus et la boutique du site.
 */
final class Commande implements TabExecutor {

    private static final List<String> SOUS_COMMANDES = List.of("give", "list", "info", "menu", "reload");

    private final SHVouchers plugin;

    Commande(SHVouchers plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command commande, String label, String[] args) {
        String sous = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (!SOUS_COMMANDES.contains(sous) || !s.hasPermission("shvouchers.admin." + sous)) {
            usage(s, label);
            return true;
        }
        switch (sous) {
            case "give" -> donner(s, label, args);
            case "list" -> lister(s);
            case "info" -> info(s, label, args);
            case "menu" -> {
                if (s instanceof Player joueur) Menu.ouvrir(plugin, joueur, 0);
                else plugin.message(s, "joueur-seulement");
            }
            case "reload" -> recharger(s);
            default -> usage(s, label);
        }
        return true;
    }

    private void usage(CommandSender s, String label) {
        List<String> permises = SOUS_COMMANDES.stream().filter(c -> s.hasPermission("shvouchers.admin." + c)).toList();
        if (permises.isEmpty()) {
            plugin.message(s, "commande-inconnue");
            return;
        }
        plugin.message(s, "usage", "{commande}", label, "{sous-commandes}", String.join("|", permises));
    }

    /** give &lt;bon&gt; [quantité] [joueur] */
    private void donner(CommandSender s, String label, String[] args) {
        if (args.length < 2) {
            plugin.message(s, "usage-give", "{commande}", label);
            return;
        }
        Bon bon = plugin.reglages().bons().get(args[1].toLowerCase(Locale.ROOT));
        if (bon == null) {
            plugin.message(s, "bon-inconnu", "{bon}", args[1]);
            return;
        }
        int quantite = 1;
        if (args.length >= 3) {
            try {
                quantite = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                quantite = 0;
            }
            // Comme /give, 100 piles au plus : au-delà, c'est un zéro de trop et le sol se couvrirait d'objets
            if (quantite < 1 || quantite > 100 * bon.modele().getMaxStackSize()) {
                plugin.message(s, "quantite-invalide", "{quantite}", args[2]);
                return;
            }
        }
        Player cible;
        if (args.length >= 4) {
            cible = plugin.getServer().getPlayerExact(args[3]);
            if (cible == null) {
                plugin.message(s, "joueur-absent", "{joueur}", args[3]);
                return;
            }
        } else if (s instanceof Player joueur) {
            cible = joueur;
        } else {
            plugin.message(s, "usage-give", "{commande}", label);
            return;
        }
        int n = quantite;
        Player joueur = cible;
        // Le don se fait sur le fil du joueur (inventaire, reste posé à ses pieds)
        joueur.getScheduler().run(plugin, t -> plugin.donner(joueur, bon, n), () -> plugin.getLogger().warning(
                joueur.getName() + " est parti avant de recevoir son don, à refaire : voucher give " + bon.id() + " " + n + " " + joueur.getName()));
        plugin.message(s, "donne", "{quantite}", String.valueOf(n), "{titre}", bon.titre(), "{bon}", bon.id(),
                "{joueur}", joueur.getName());
    }

    private void lister(CommandSender s) {
        Reglages r = plugin.reglages();
        plugin.message(s, "liste.titre", "{nombre}", String.valueOf(r.bons().size()));
        for (Bon bon : r.bons().values()) {
            plugin.message(s, "liste.ligne", "{bon}", bon.id(), "{titre}", bon.titre(),
                    "{materiau}", bon.modele().getType().getKey().getKey());
        }
        long[] stats = plugin.statistiques();
        plugin.message(s, "liste.statistiques", "{utilisations}", String.valueOf(stats[0]), "{micro}", String.valueOf(stats[1]));
    }

    private void info(CommandSender s, String label, String[] args) {
        if (args.length < 2) {
            plugin.message(s, "usage-info", "{commande}", label);
            return;
        }
        Reglages r = plugin.reglages();
        Bon bon = r.bons().get(args[1].toLowerCase(Locale.ROOT));
        if (bon == null) {
            plugin.message(s, "bon-inconnu", "{bon}", args[1]);
            return;
        }
        String oui = r.messages().getString("info.oui", "oui");
        String non = r.messages().getString("info.non", "non");
        boolean survie = bon.survieSeulement() != null ? bon.survieSeulement() : r.survieSeulement();
        boolean secondaire = bon.mainSecondaire() != null ? bon.mainSecondaire() : r.mainSecondaire();
        List<String> permissions = new ArrayList<>();
        if (!bon.permissionRequise().isEmpty()) permissions.add("+" + bon.permissionRequise());
        bon.refusSiPermission().forEach(p -> permissions.add("-" + p));
        plugin.message(s, "info.titre", "{bon}", bon.id(), "{titre}", bon.titre());
        plugin.message(s, "info.objet", "{materiau}", bon.modele().getType().getKey().getKey(), "{fichier}", "bons/" + bon.id() + ".yml");
        plugin.message(s, "info.conditions", "{survie}", survie ? oui : non, "{secondaire}", secondaire ? oui : non,
                "{confirmation}", bon.confirmation() ? oui : non,
                "{permissions}", permissions.isEmpty() ? non : String.join(" ", permissions));
        if (bon.unSeulParAppui()) plugin.message(s, "info.appui");
        if (bon.tirage() != null) {
            plugin.message(s, "info.tirage", "{min}", String.valueOf(bon.tirage().min()), "{max}", String.valueOf(bon.tirage().max()),
                    "{pas}", String.valueOf(bon.tirage().pas()));
        }
        for (String c : bon.commandes()) plugin.message(s, "info.commande", "{commande}", c);
    }

    private void recharger(CommandSender s) {
        List<String> problemes = plugin.recharger();
        for (String p : problemes) {
            plugin.getLogger().warning(p);
            plugin.message(s, "recharge.probleme", "{probleme}", p);
        }
        plugin.message(s, "recharge.fait", "{nombre}", String.valueOf(plugin.reglages().bons().size()));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command commande, String label, String[] args) {
        if (args.length == 1) {
            return filtrer(SOUS_COMMANDES.stream().filter(c -> s.hasPermission("shvouchers.admin." + c)).toList(), args[0]);
        }
        String sous = args[0].toLowerCase(Locale.ROOT);
        if (!s.hasPermission("shvouchers.admin." + sous)) return List.of();
        if (args.length == 2 && (sous.equals("give") || sous.equals("info"))) {
            return filtrer(plugin.reglages().bons().values().stream().map(Bon::id).toList(), args[1]);
        }
        if (sous.equals("give") && args.length == 3) return filtrer(List.of("1", "16", "64"), args[2]);
        if (sous.equals("give") && args.length == 4) {
            return filtrer(plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList(), args[3]);
        }
        return List.of();
    }

    private static List<String> filtrer(List<String> choix, String debut) {
        String d = debut.toLowerCase(Locale.ROOT);
        return choix.stream().filter(c -> c.toLowerCase(Locale.ROOT).startsWith(d)).toList();
    }
}
