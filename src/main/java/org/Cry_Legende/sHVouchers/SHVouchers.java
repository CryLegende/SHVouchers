package org.Cry_Legende.sHVouchers;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.socle.ConversionObjets;
import org.Cry_Legende.socle.Dons;
import org.Cry_Legende.socle.Ecriture;
import org.Cry_Legende.socle.FichierConfig;
import org.Cry_Legende.socle.NomsJeu;
import org.Cry_Legende.socle.Socle;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

public final class SHVouchers extends JavaPlugin {

    static final String BYPASS = "shvouchers.bypass";
    private static final int PLACE_MAIN_SECONDAIRE = 40;
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer TEXTE = PlainTextComponentSerializer.plainText();

    private NamespacedKey cleBon;
    private NamespacedKey cleAncienne;
    private NamespacedKey cleFeu;
    private volatile Reglages reglages;
    private ConversionObjets conversion;
    private Set<Material> materiauxConversion = Set.of();

    // Joueurs qui ont cliqué une première fois un bon à confirmation : quel bon, jusqu'à quand
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();
    // Dernier clic droit de chaque joueur avec un bon en main
    private final Map<UUID, Clic.Instant> derniersClics = new ConcurrentHashMap<>();
    // Dons demandés d'un autre fil que celui du joueur, en attente de son prochain tick
    private final Set<Runnable> donsEnAttente = ConcurrentHashMap.newKeySet();
    private final AtomicLong utilisations = new AtomicLong();
    private final AtomicLong nanosUtilisations = new AtomicLong();

    private record Attente(String bon, long fin) {
    }

    /** Un bon reconnu dans un objet ; ancien : l'objet a une marque d'avant et doit devenir le bon actuel. */
    record Reconnu(Bon bon, boolean ancien) {
    }

    @Override
    public void onEnable() {
        Socle.demarrer(this);
        cleBon = new NamespacedKey(this, "bon");
        cleAncienne = Objects.requireNonNull(NamespacedKey.fromString("crazyvouchers:crazyvouchers_voucher_item"));
        cleFeu = new NamespacedKey(this, "feu");

        List<String> problemes = new ArrayList<>();
        Reglages lus = lire(null, problemes);
        problemes.forEach(p -> getLogger().severe(p));
        reglages = lus;
        demarrerConversion();
        getLogger().info(lus.bons().size() + " bon(s) chargé(s).");

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new Ecouteur(this), this);
        pm.registerEvents(new Menu.Ecouteur(this), this);
        Commande commande = new Commande(this);
        PluginCommand c = Objects.requireNonNull(getCommand("shvouchers"));
        c.setExecutor(commande);
        c.setTabCompleter(commande);
    }

    @Override
    public void onDisable() {
        donsEnAttente.forEach(Runnable::run); // il n'y a plus de tick pour eux
        donsEnAttente.clear();
        if (conversion != null) conversion.arreter();
        conversion = null;
        Menu.fermerTout(this);
        attentes.clear();
        derniersClics.clear();
    }

    // ------------------------------------------------------------------ chargement

    /**
     * Relit config.yml, messages.yml et bons/. Un fichier illisible garde sa version précédente.
     *
     * @return les problèmes rencontrés, vide si tout est rechargé
     */
    List<String> recharger() {
        List<String> problemes = new ArrayList<>();
        reglages = lire(reglages, problemes);
        demarrerConversion();
        attentes.clear();
        return problemes;
    }

    private Reglages lire(Reglages avant, List<String> problemes) {
        YamlConfiguration config = fichier("config.yml", avant, problemes);
        YamlConfiguration messages = fichier("messages.yml", avant, problemes);
        if (config == null) config = avant != null ? null : jar("config.yml");
        if (messages == null) messages = avant != null ? avant.messages() : jar("messages.yml");
        else LecteurBon.verifierTextes(messages, "messages.yml", problemes);

        Map<String, Bon> bons = lireBons(avant, problemes);
        Set<Material> materiaux = EnumSet.noneOf(Material.class);
        Set<String> noms = new HashSet<>();
        for (Bon b : bons.values()) {
            materiaux.add(b.modele().getType());
            String nom = nomSimple(b.modele());
            if (nom != null) noms.add(nom);
        }
        connus(materiaux, noms);

        if (config == null) {
            // config.yml illisible au rechargement : ses anciennes valeurs restent, les bons et les textes changent
            return new Reglages(avant.survieSeulement(), avant.mainSecondaire(), avant.delaiConfirmationMs(), avant.journal(),
                    avant.sonRefus(), avant.sonMenuDon(), avant.sonMenuPage(), avant.interdits(), avant.menuPagePrecedente(),
                    avant.menuPageSuivante(), messages, bons, Set.copyOf(materiaux), Set.copyOf(noms));
        }
        Set<String> interdits = new HashSet<>();
        for (String ecrit : config.getStringList("interdit-dans")) {
            String usage = ecrit.strip().toLowerCase(Locale.ROOT);
            if (Ecouteur.USAGES.contains(usage)) interdits.add(usage);
            else problemes.add("config.yml interdit-dans : « " + ecrit + " » inconnu, ignoré. Usages : " + String.join(", ", Ecouteur.USAGES) + ".");
        }
        Material precedente = NomsJeu.materiau(config.getString("menu.page-precedente"), getLogger(), "config.yml menu.page-precedente");
        Material suivante = NomsJeu.materiau(config.getString("menu.page-suivante"), getLogger(), "config.yml menu.page-suivante");
        return new Reglages(
                config.getBoolean("conditions.survie-seulement"),
                config.getBoolean("conditions.main-secondaire"),
                1000L * Math.max(1, config.getInt("conditions.delai-confirmation")),
                config.getString("journal", ""),
                LecteurBon.son(config.getConfigurationSection("sons.refus"), getLogger(), "config.yml sons.refus"),
                LecteurBon.son(config.getConfigurationSection("sons.menu-don"), getLogger(), "config.yml sons.menu-don"),
                LecteurBon.son(config.getConfigurationSection("sons.menu-page"), getLogger(), "config.yml sons.menu-page"),
                Set.copyOf(interdits),
                precedente == null ? Material.ARROW : precedente,
                suivante == null ? Material.ARROW : suivante,
                messages, bons, Set.copyOf(materiaux), Set.copyOf(noms));
    }

    /** Un fichier du dossier, complété avec les options nouvelles du jar ; null s'il est illisible. */
    private YamlConfiguration fichier(String nom, Reglages avant, List<String> problemes) {
        try {
            return FichierConfig.charger(this, nom);
        } catch (IOException | InvalidConfigurationException e) {
            problemes.add(nom + " illisible, " + (avant == null ? "valeurs du jar utilisées" : "version précédente gardée") + " : " + detail(e));
            return null;
        }
    }

    private YamlConfiguration jar(String nom) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(texteDuJar(nom));
        } catch (InvalidConfigurationException e) {
            getLogger().log(Level.SEVERE, nom + " du jar illisible", e);
        }
        return y;
    }

    private String texteDuJar(String nom) {
        try (InputStream in = getResource(nom)) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, nom + " du jar illisible", e);
            return "";
        }
    }

    /** Les bons de bons/, triés par nom de fichier. Au tout premier démarrage, le dossier reçoit les bons d'exemple. */
    private Map<String, Bon> lireBons(Reglages avant, List<String> problemes) {
        File dossier = new File(getDataFolder(), "bons");
        if (!dossier.isDirectory()) {
            for (String exemple : List.of("bons/diamants.yml", "bons/vitesse.yml", "bons/coffre-surprise.yml")) {
                if (getResource(exemple) != null) saveResource(exemple, false);
            }
        }
        File[] fichiers = dossier.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (fichiers == null) fichiers = new File[0];
        Arrays.sort(fichiers);
        String modele = texteDuJar("modele-bon.yml");
        Map<String, Bon> bons = new LinkedHashMap<>();
        for (File f : fichiers) {
            String id = f.getName().substring(0, f.getName().length() - 4);
            String cle = id.toLowerCase(Locale.ROOT);
            String nom = "bons/" + f.getName();
            if (bons.containsKey(cle)) {
                problemes.add(nom + " : un autre fichier porte déjà ce nom (majuscules mises à part), ignoré.");
                continue;
            }
            try {
                // Lu tel quel : un fichier de bon est du contenu, le jar n'y ajoute rien
                YamlConfiguration y = FichierConfig.lire(f.toPath());
                problemes.addAll(LecteurBon.avis(nom, Files.readString(f.toPath()).replace("\uFEFF", ""), modele));
                bons.put(cle, LecteurBon.lire(id, y, cleBon, getLogger(), nom));
            } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                // Un fichier fautif n'emporte que son bon : les autres restent des bons, pas des objets du jeu
                Bon ancien = avant == null ? null : avant.bons().get(cle);
                problemes.add(nom + " refusé (" + detail(e) + ")" + (ancien != null ? ", version précédente gardée." : ", bon pas chargé."));
                if (ancien != null) bons.put(cle, ancien);
            }
        }
        return Collections.unmodifiableMap(bons);
    }

    /**
     * Matières et noms (sans couleurs) de tous les bons déjà chargés un jour, gardés dans donnees.yml : un bon donné avant
     * un changement de matière ou de nom est encore reconnu et remplacé par le bon actuel. Ajoute ceux de maintenant.
     */
    private void connus(Set<Material> materiaux, Set<String> noms) {
        File f = new File(getDataFolder(), "donnees.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        int avant = materiaux.size() + noms.size();
        Set<Material> lus = EnumSet.noneOf(Material.class);
        for (String nom : y.getStringList("materiaux")) {
            Material m = Material.matchMaterial(nom);
            if (m != null) lus.add(m);
        }
        Set<String> nomsLus = new HashSet<>(y.getStringList("noms"));
        boolean nouveau = !lus.containsAll(materiaux) || !nomsLus.containsAll(noms);
        materiaux.addAll(lus);
        noms.addAll(nomsLus);
        if (!nouveau && materiaux.size() + noms.size() >= avant) return;
        y.options().setHeader(List.of("Tenu par le plugin, ne pas modifier : matières et noms de tous les bons déjà chargés,",
                "pour que les bons donnés avant un changement de matière ou de nom deviennent eux aussi le bon actuel."));
        y.set("materiaux", materiaux.stream().map(m -> m.getKey().toString()).sorted().toList());
        y.set("noms", noms.stream().sorted().toList());
        try {
            Ecriture.ecrire(f.toPath(), y.saveToString());
        } catch (IOException e) {
            getLogger().warning("donnees.yml : écriture impossible (" + e.getMessage() + ").");
        }
    }

    private void demarrerConversion() {
        Set<Material> voulus = reglages.materiaux();
        if (conversion != null && voulus.equals(materiauxConversion)) return;
        if (conversion != null) conversion.arreter();
        conversion = null;
        materiauxConversion = voulus;
        if (voulus.isEmpty()) return;
        // Bons d'un format plus ancien, ou dont le fichier a changé depuis : remplacés par le bon actuel
        conversion = new ConversionObjets(this, voulus, (objet, porteur) -> {
            Reconnu r = reconnaitre(objet);
            return r == null ? null : r.bon().modele().clone();
        });
    }

    /** Le problème d'un fichier (« ligne 12 : un guillemet ouvert et jamais refermé »), sans son nom que la phrase donne déjà. */
    static String detail(Exception e) {
        Throwable t = e instanceof InvalidConfigurationException && e.getCause() != null ? e.getCause() : e;
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m.replace('\n', ' ').strip();
    }

    // ------------------------------------------------------------------ reconnaissance

    Reglages reglages() {
        return reglages;
    }

    NamespacedKey cleBon() {
        return cleBon;
    }

    NamespacedKey cleFeu() {
        return cleFeu;
    }

    /**
     * Le bon d'un objet, sous sa marque actuelle ou une marque d'avant ; null pour tout autre objet. La sortie est
     * immédiate pour un objet sans marque (aucune copie des données de l'objet).
     */
    Reconnu reconnaitre(ItemStack objet) {
        if (objet == null || objet.isEmpty()) return null;
        Map<String, Bon> bons = reglages.bons();
        PersistentDataContainerView donnees = objet.getPersistentDataContainer();
        String id = donnees.get(cleBon, PersistentDataType.STRING);
        if (id != null) {
            Bon bon = bons.get(id.toLowerCase(Locale.ROOT));
            return bon == null ? null : new Reconnu(bon, false);
        }
        String ancien = donnees.get(cleAncienne, PersistentDataType.STRING);
        if (ancien == null && donnees.isEmpty() && candidatRacine(objet)) ancien = idRacine(objet);
        if (ancien == null || ancien.isEmpty()) return null;
        Bon bon = bons.get(ancien.toLowerCase(Locale.ROOT));
        return bon == null ? null : new Reconnu(bon, true);
    }

    /** Vrai pour un bon, quelle que soit sa marque, même si son fichier n'est pas chargé. */
    boolean estBon(ItemStack objet) {
        if (objet == null || objet.isEmpty()) return false;
        PersistentDataContainerView donnees = objet.getPersistentDataContainer();
        if (donnees.has(cleBon) || donnees.has(cleAncienne)) return true;
        return donnees.isEmpty() && candidatRacine(objet) && idRacine(objet) != null;
    }

    /**
     * Seul un objet qui peut porter la marque la plus ancienne est lu en entier : matière d'un bon et nom d'un bon. Les
     * autres objets nommés de ces matières (têtes de décoration…) ne coûtent qu'une comparaison de nom.
     */
    private boolean candidatRacine(ItemStack objet) {
        Reglages r = reglages;
        if (!r.materiaux().contains(objet.getType())) return false;
        String nom = nomSimple(objet);
        return nom != null && r.noms().contains(nom);
    }

    /**
     * Nom donné à l'objet réduit à ses lettres et chiffres, en minuscules (« Spawner Mystère  (Commun) » et « Spawner
     * Mystère (Commun) » se valent) ; null s'il n'en a pas.
     */
    private static String nomSimple(ItemStack objet) {
        Component nom = objet.getData(DataComponentTypes.CUSTOM_NAME);
        if (nom == null) return null;
        String texte = TEXTE.serialize(nom);
        StringBuilder b = new StringBuilder(texte.length());
        texte.codePoints().filter(Character::isLetterOrDigit).map(Character::toLowerCase).forEach(b::appendCodePoint);
        return b.isEmpty() ? null : b.toString();
    }

    /** Identifiant rangé à la racine des données de l'objet (marque la plus ancienne), null s'il n'y en a pas. */
    private String idRacine(ItemStack objet) {
        try {
            return Snbt.cleDesDonnees(objet.getItemMeta().getAsComponentString(), "voucher");
        } catch (RuntimeException e) {
            getLogger().log(Level.FINE, "Lecture de la marque d'un objet impossible", e);
            return null;
        }
    }

    // ------------------------------------------------------------------ utilisation

    /**
     * Le joueur fait un clic droit avec un bon. Appelé sur le fil du joueur : les conditions et la confirmation se jugent ici,
     * le bon n'est pris qu'au tick suivant, avec ses commandes (voir {@link #consommer}).
     *
     * @param maintenu le bouton n'a pas été relâché depuis le clic d'avant
     */
    void utiliser(Player joueur, EquipmentSlot main, Bon bon, boolean maintenu) {
        if (maintenu && bon.unSeulParAppui()) return;
        long debut = System.nanoTime();
        Reglages r = reglages;
        boolean secondaire = bon.mainSecondaire() != null ? bon.mainSecondaire() : r.mainSecondaire();
        if (main == EquipmentSlot.OFF_HAND && !secondaire) {
            refuser(joueur, r, r.messages().getString("refus.main-secondaire", ""), bon);
            return;
        }
        boolean survie = bon.survieSeulement() != null ? bon.survieSeulement() : r.survieSeulement();
        if (survie && joueur.getGameMode() == GameMode.CREATIVE) {
            refuser(joueur, r, r.messages().getString("refus.survie", ""), bon);
            return;
        }
        if (!joueur.hasPermission(BYPASS)) {
            boolean refuse = !bon.permissionRequise().isEmpty() && !joueur.hasPermission(bon.permissionRequise());
            for (String permission : bon.refusSiPermission()) {
                if (refuse) break;
                refuse = joueur.hasPermission(permission);
            }
            if (refuse) {
                String texte = bon.messageRefus().isEmpty() ? r.messages().getString("refus.permission", "") : bon.messageRefus();
                refuser(joueur, r, texte, bon);
                return;
            }
        }
        if (bon.confirmation()) {
            long maintenant = System.currentTimeMillis();
            UUID uuid = joueur.getUniqueId();
            Attente attente = attentes.get(uuid);
            boolean enCours = attente != null && attente.bon().equals(bon.id()) && maintenant <= attente.fin();
            if (enCours && maintenu) return; // le bouton gardé enfoncé n'est pas un deuxième clic
            if (!enCours) {
                attentes.put(uuid, new Attente(bon.id(), maintenant + r.delaiConfirmationMs()));
                envoyer(joueur, r.messages().getString("confirmation", ""), "{titre}", bon.titre(), "{bon}", bon.id(),
                        "{secondes}", String.valueOf(r.delaiConfirmationMs() / 1000));
                return;
            }
            attentes.remove(uuid);
        }
        int place = main == EquipmentSlot.OFF_HAND ? PLACE_MAIN_SECONDAIRE : joueur.getInventory().getHeldItemSlot();
        long auClic = System.nanoTime() - debut;
        getServer().getScheduler().runTask(this, () -> consommer(joueur, place, bon, auClic));
    }

    /**
     * Prend un bon dans la case du clic et donne ce qu'il contient, d'un seul tenant sur le fil principal, comme les commandes
     * tapées dans la console. Un joueur parti, un bon rangé ailleurs ou un serveur arrêté depuis le clic : rien n'est pris. Un
     * bon n'est donc jamais pris sans que ses commandes partent.
     */
    private void consommer(Player joueur, int place, Bon bon, long auClic) {
        if (getServer().getPlayer(joueur.getUniqueId()) != joueur) return;
        long debut = System.nanoTime();
        PlayerInventory inventaire = joueur.getInventory();
        ItemStack pile = inventaire.getItem(place);
        Reconnu reconnu = reconnaitre(pile);
        if (reconnu == null || !reconnu.bon().id().equals(bon.id())) return;
        inventaire.setItem(place, pile.getAmount() > 1 ? pile.asQuantity(pile.getAmount() - 1) : null);

        String nom = joueur.getName();
        String montant = bon.tirage() == null ? "" : String.valueOf(bon.tirage().tirer());
        try {
            if (bon.messagePret() != null) joueur.sendMessage(bon.messagePret());
            else envoyer(joueur, bon.message(), "{joueur}", nom, "{titre}", bon.titre(), "{bon}", bon.id(), "{montant}", montant);
            jouer(joueur, bon.son());
            if (bon.feu() != null) feuArtifice(joueur.getLocation(), bon.feu());
        } catch (RuntimeException e) {
            // Le bon est pris : un texte ou un effet en erreur ne prive pas le joueur de ce qu'il contient
            getLogger().log(Level.WARNING, "Message ou effet du bon « " + bon.id() + " » en erreur, ses commandes partent quand même", e);
        }
        utilisations.incrementAndGet();
        nanosUtilisations.addAndGet(auClic + System.nanoTime() - debut);

        for (String commande : bon.commandes()) {
            lancer(remplacer(commande, "{joueur}", nom, "{bon}", bon.id(), "{titre}", bon.titre(), "{montant}", montant));
        }
        // Ce que donnent les commandes (argent, grade, clé) est déjà écrit, l'inventaire ne l'est sinon que toutes les quelques
        // minutes : un serveur coupé net rendrait un bon déjà utilisé
        if (joueur.isOnline()) joueur.saveData();
        lancer(remplacer(reglages.journal(), "{joueur}", nom, "{bon}", bon.id(), "{titre}", bon.titre(), "{montant}", montant));
    }

    /** Remplace dans la main du joueur un bon d'une marque d'avant par le bon actuel, même quantité. */
    void remplacerEnMain(Player joueur, EquipmentSlot main, Bon bon) {
        ItemStack enMain = joueur.getInventory().getItem(main);
        joueur.getInventory().setItem(main, bon.objet(enMain.getAmount()));
    }

    private void lancer(String commande) {
        String c = commande.startsWith("/") ? commande.substring(1) : commande;
        if (c.isBlank()) return;
        try {
            if (!getServer().dispatchCommand(getServer().getConsoleSender(), c)) {
                getLogger().warning("Commande d'un bon inconnue : " + c);
            }
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "Commande d'un bon en erreur : " + c, e);
        }
    }

    private void refuser(Player joueur, Reglages r, String texte, Bon bon) {
        envoyer(joueur, texte, "{titre}", bon.titre(), "{bon}", bon.id(), "{joueur}", joueur.getName());
        jouer(joueur, r.sonRefus());
    }

    void jouer(Player joueur, Bon.Son son) {
        if (son != null) joueur.playSound(joueur, son.son(), SoundCategory.PLAYERS, son.volume(), son.hauteur());
    }

    private void feuArtifice(Location lieu, Bon.FeuArtifice feu) {
        Firework fusee = lieu.getWorld().spawn(lieu, Firework.class, f -> {
            FireworkMeta meta = f.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(feu.forme()).withColor(feu.couleurs()).build());
            meta.setPower(0);
            f.setFireworkMeta(meta);
            f.getPersistentDataContainer().set(cleFeu, PersistentDataType.BOOLEAN, true);
        });
        fusee.getScheduler().runDelayed(this, t -> fusee.detonate(), null, 2L);
    }

    void oublier(UUID joueur) {
        attentes.remove(joueur);
        derniersClics.remove(joueur);
    }

    /** Note un clic droit du joueur avec un bon en main et dit ce qu'il est par rapport au précédent. */
    Clic noterClic(Player joueur) {
        Clic.Instant maintenant = new Clic.Instant(System.nanoTime(), getServer().getCurrentTick());
        return Clic.suite(derniersClics.put(joueur.getUniqueId(), maintenant), maintenant);
    }

    /** Utilisations depuis le démarrage et coût moyen de la part du plugin (sans les commandes lancées), en µs. */
    long[] statistiques() {
        long n = utilisations.get();
        return new long[] {n, n == 0 ? 0 : nanosUtilisations.get() / n / 1000};
    }

    // ------------------------------------------------------------------ dons

    /**
     * Donne des bons à un joueur : inventaire d'abord, le reste posé sur lui. Sur son fil (console, box, lucky block, menu), tout
     * de suite : un joueur qui part ou un serveur qui s'arrête dans le même tick ne perd rien. D'un autre fil, à son prochain tick.
     */
    void donner(Player joueur, Bon bon, int quantite) {
        if (getServer().isOwnedByCurrentRegion(joueur)) {
            Dons.donner(joueur, bon.objet(quantite));
            return;
        }
        Runnable don = () -> Dons.donner(joueur, bon.objet(quantite));
        Runnable parti = () -> {
            donsEnAttente.remove(don);
            getLogger().warning(joueur.getName() + " est parti avant de recevoir son don, à refaire : voucher give " + bon.id() + " "
                    + quantite + " " + joueur.getName());
        };
        donsEnAttente.add(don);
        if (joueur.getScheduler().run(this, t -> {
            if (donsEnAttente.remove(don)) don.run();
        }, parti) == null) parti.run();
    }

    // ------------------------------------------------------------------ textes

    /** Envoie un texte MiniMessage avec ses valeurs ; un texte vide n'est pas envoyé. */
    void envoyer(CommandSender destinataire, String texte, String... valeurs) {
        if (texte == null || texte.isEmpty()) return;
        destinataire.sendMessage(texte(texte, valeurs));
    }

    /** Texte d'une clé de messages.yml. */
    void message(CommandSender destinataire, String cle, String... valeurs) {
        envoyer(destinataire, reglages.messages().getString(cle, ""), valeurs);
    }

    Component texte(String texte, String... valeurs) {
        String[] echappees = valeurs.clone();
        for (int i = 1; i < echappees.length; i += 2) echappees[i] = MM.escapeTags(echappees[i]);
        return MM.deserialize(remplacer(texte, echappees));
    }

    static String remplacer(String texte, String... valeurs) {
        String resultat = texte;
        for (int i = 0; i + 1 < valeurs.length; i += 2) resultat = resultat.replace(valeurs[i], valeurs[i + 1]);
        return resultat;
    }
}
