package org.Cry_Legende.sHVouchers;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.socle.FusionYaml;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Construit un {@link Bon} à partir de son fichier. Les options sont décrites dans l'en-tête de config.yml. */
final class LecteurBon {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern EMPREINTE = Pattern.compile("[0-9a-fA-F]{40,64}");
    private static final Map<String, Color> COULEURS = Map.ofEntries(
            Map.entry("aqua", Color.AQUA), Map.entry("black", Color.BLACK), Map.entry("blue", Color.BLUE),
            Map.entry("fuchsia", Color.FUCHSIA), Map.entry("gray", Color.GRAY), Map.entry("green", Color.GREEN),
            Map.entry("lime", Color.LIME), Map.entry("maroon", Color.MAROON), Map.entry("navy", Color.NAVY),
            Map.entry("olive", Color.OLIVE), Map.entry("orange", Color.ORANGE), Map.entry("purple", Color.PURPLE),
            Map.entry("red", Color.RED), Map.entry("silver", Color.SILVER), Map.entry("teal", Color.TEAL),
            Map.entry("white", Color.WHITE), Map.entry("yellow", Color.YELLOW));

    private LecteurBon() {
    }

    /**
     * @param fichier nom du fichier, pour les avertissements (« bons/vip.yml »)
     * @throws IllegalArgumentException si le bon ne peut pas servir (matériau absent ou inconnu, texte illisible, aucune
     *                                  commande, tirage impossible) : mieux vaut un bon refusé ici qu'un bon pris pour rien
     */
    static Bon lire(String id, YamlConfiguration y, NamespacedKey cle, Logger log, String fichier) {
        ConfigurationSection o = y.getConfigurationSection("objet");
        if (o == null) throw new IllegalArgumentException("section objet absente");
        Material materiau = NomsJeu.materiau(o.getString("materiau"), log, fichier + " objet.materiau");
        if (materiau == null || !materiau.isItem() || materiau.isAir()) {
            throw new IllegalArgumentException("objet.materiau absent ou inconnu (« " + o.getString("materiau") + " »)");
        }

        ItemStack objet = ItemStack.of(materiau);
        String nom = o.getString("nom", "");
        if (!nom.isEmpty()) objet.setData(DataComponentTypes.CUSTOM_NAME, texteObjet(nom, "objet.nom"));
        List<String> description = o.getStringList("description");
        if (!description.isEmpty()) {
            objet.setData(DataComponentTypes.LORE,
                    ItemLore.lore(description.stream().map(l -> texteObjet(l, "objet.description")).toList()));
        }
        if (o.isBoolean("brillance")) objet.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, o.getBoolean("brillance"));

        String modele = o.getString("modele", "");
        if (!modele.isBlank()) {
            NamespacedKey k = NamespacedKey.fromString(modele.strip().toLowerCase(Locale.ROOT));
            if (k == null) log.warning(fichier + " objet.modele : « " + modele + " » n'est pas un identifiant, option ignorée.");
            else objet.setData(DataComponentTypes.ITEM_MODEL, Key.key(k.getNamespace(), k.getKey()));
        }

        Set<DataComponentType> masques = new LinkedHashSet<>();
        for (String nomComposant : o.getStringList("composants-masques")) {
            DataComponentType type = NomsJeu.chercher(RegistryAccess.registryAccess().getRegistry(RegistryKey.DATA_COMPONENT_TYPE),
                    nomComposant, log, fichier + " objet.composants-masques", "composant");
            if (type != null) masques.add(type);
        }
        boolean infoBulleMasquee = o.getBoolean("info-bulle-masquee", false);
        if (infoBulleMasquee || !masques.isEmpty()) {
            objet.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                    .hideTooltip(infoBulleMasquee).hiddenComponents(masques).build());
        }

        ConfigurationSection garniture = o.getConfigurationSection("garniture");
        if (garniture != null) {
            TrimMaterial matiere = NomsJeu.chercher(RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL),
                    garniture.getString("materiau"), log, fichier + " objet.garniture.materiau", "matière de garniture");
            TrimPattern motif = NomsJeu.chercher(RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN),
                    garniture.getString("motif"), log, fichier + " objet.garniture.motif", "motif de garniture");
            if (matiere != null && motif != null) {
                objet.setData(DataComponentTypes.TRIM, ItemArmorTrim.itemArmorTrim(new ArmorTrim(matiere, motif)).build());
            }
        }

        String tete = o.getString("tete", "");
        if (!tete.isBlank()) {
            if (materiau != Material.PLAYER_HEAD) {
                log.warning(fichier + " objet.tete : seulement pour le matériau player_head, option ignorée.");
            } else {
                objet.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile()
                        .addProperty(new ProfileProperty("textures", texture(tete.strip()))).build());
            }
        }

        objet.editPersistentDataContainer(pdc -> pdc.set(cle, PersistentDataType.STRING, id));

        String titre = y.getString("titre", "");
        if (titre.isBlank()) {
            titre = nom.isEmpty() ? id : PlainTextComponentSerializer.plainText().serialize(MM.deserialize(nom)).strip();
        }
        texte(titre, "titre");

        ConfigurationSection c = y.getConfigurationSection("conditions");
        Boolean survie = c != null && c.isBoolean("survie-seulement") ? c.getBoolean("survie-seulement") : null;
        Boolean secondaire = c != null && c.isBoolean("main-secondaire") ? c.getBoolean("main-secondaire") : null;
        boolean confirmation = c != null && c.getBoolean("confirmation", false);
        boolean unSeulParAppui = c != null && c.getBoolean("un-seul-par-appui", false);
        String requise = c == null ? "" : c.getString("permission-requise", "").strip();
        List<String> refus = c == null ? List.of() : c.getStringList("refus-si-permission").stream()
                .map(String::strip).filter(s -> !s.isEmpty()).toList();
        String messageRefus = c == null ? "" : c.getString("message-refus", "");
        texte(messageRefus, "conditions.message-refus");

        Bon.Tirage tirage = null;
        ConfigurationSection t = y.getConfigurationSection("tirage");
        if (t != null) {
            long min = t.getLong("min");
            long max = t.getLong("max");
            long pas = Math.max(1, t.getLong("pas", 1));
            if (max < min) throw new IllegalArgumentException("tirage : max (" + max + ") plus petit que min (" + min + ")");
            tirage = new Bon.Tirage(min, max, pas);
        }

        Bon.Son son = null;
        Bon.FeuArtifice feu = null;
        ConfigurationSection effet = y.getConfigurationSection("effet");
        if (effet != null) {
            son = son(effet.getConfigurationSection("son"), log, fichier + " effet.son");
            ConfigurationSection f = effet.getConfigurationSection("feu-artifice");
            if (f != null) {
                List<Color> couleurs = new ArrayList<>();
                for (String nomCouleur : f.getStringList("couleurs")) {
                    Color couleur = couleur(nomCouleur);
                    if (couleur == null) log.warning(fichier + " effet.feu-artifice.couleurs : couleur inconnue « " + nomCouleur + " », ignorée.");
                    else couleurs.add(couleur);
                }
                FireworkEffect.Type forme = FireworkEffect.Type.BALL_LARGE;
                String nomForme = f.getString("forme", "").strip().toUpperCase(Locale.ROOT);
                if (!nomForme.isEmpty()) {
                    try {
                        forme = FireworkEffect.Type.valueOf(nomForme);
                    } catch (IllegalArgumentException e) {
                        log.warning(fichier + " effet.feu-artifice.forme : « " + nomForme + " » inconnue, ball_large prise.");
                    }
                }
                if (couleurs.isEmpty()) couleurs.add(Color.WHITE);
                feu = new Bon.FeuArtifice(forme, List.copyOf(couleurs));
            }
        }

        List<String> commandes = List.copyOf(y.getStringList("commandes"));
        controler(commandes, tirage);
        String message = y.getString("message", "");
        Component lu = texte(message, "message");
        // Mis en forme une fois pour toutes quand rien n'y change d'un joueur à l'autre
        Component pret = message.isEmpty() || message.contains("{") ? null : lu;
        return new Bon(id, titre, objet, survie, secondaire, confirmation, unSeulParAppui, requise, refus, messageRefus,
                message, pret, commandes, tirage, son, feu);
    }

    /** Refuse un bon qui serait pris au joueur sans rien lui donner. */
    static void controler(List<String> commandes, Bon.Tirage tirage) {
        if (commandes.stream().allMatch(String::isBlank)) {
            throw new IllegalArgumentException("aucune commande : le bon serait pris sans rien donner");
        }
        if (tirage == null && commandes.stream().anyMatch(s -> s.contains("{montant}"))) {
            throw new IllegalArgumentException("{montant} dans commandes, mais pas de section tirage");
        }
    }

    /**
     * Ce qui ne sera pas lu dans le fichier d'un bon, en phrases : option inconnue (avec celle qui lui ressemble), valeur du
     * mauvais genre, option écrite deux fois.
     *
     * @param modele texte de modele-bon.yml, qui porte toutes les options d'un bon
     */
    static List<String> avis(String fichier, String texte, String modele) {
        List<String> phrases = new ArrayList<>();
        for (FusionYaml.Avis a : FusionYaml.verifier(texte, modele, List.of())) {
            phrases.add(fichier + ", ligne " + a.ligne() + " : " + switch (a.genre()) {
                case INCONNUE -> "l'option « " + a.chemin() + " » n'existe pas"
                        + (a.attendu() == null ? "." : ", vouliez-vous écrire « " + a.attendu() + " » ?");
                case GENRE -> "« " + a.chemin() + " » attend " + a.attendu() + ".";
                case DOUBLE -> "« " + a.chemin() + " » est déjà écrit ligne " + a.attendu() + ", seule la dernière compte.";
            });
        }
        return phrases;
    }

    /** Son d'une section {nom, volume, hauteur} ; null si la section manque ou si le nom est vide. */
    static Bon.Son son(ConfigurationSection s, Logger log, String ou) {
        if (s == null) return null;
        String nom = s.getString("nom", "");
        if (nom.isBlank() || nom.equalsIgnoreCase("none")) return null;
        Sound son = NomsJeu.son(nom, log, ou + ".nom");
        if (son == null) return null;
        return new Bon.Son(son, (float) s.getDouble("volume", 1.0), (float) s.getDouble("hauteur", 1.0));
    }

    /** Texte d'un objet : sans italique, sauf là où le texte le demande. */
    private static Component texteObjet(String texte, String option) {
        return texte(texte, option).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Texte MiniMessage, lu dès le chargement : il lève une erreur sur un code couleur § et le fichier en cause est nommé. */
    static Component texte(String texte, String option) {
        try {
            return MM.deserialize(texte);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(option + " : texte illisible « " + texte + " », écrire les couleurs <red>, <bold>… et non §c, §l", e);
        }
    }

    /** Retire de messages.yml les textes illisibles : celui du jar prend leur place, et chacun est nommé dans les problèmes. */
    static void verifierTextes(YamlConfiguration messages, String fichier, List<String> problemes) {
        for (String cle : messages.getKeys(true)) {
            List<String> textes = messages.isList(cle) ? messages.getStringList(cle)
                    : messages.isString(cle) ? List.of(messages.getString(cle, "")) : List.of();
            try {
                textes.forEach(texte -> texte(texte, fichier + " " + cle));
            } catch (IllegalArgumentException e) {
                problemes.add(e.getMessage() + ". Le texte d'usine le remplace.");
                messages.set(cle, null);
            }
        }
    }

    /** Valeur « textures » d'une tête : empreinte de la texture, adresse de la texture ou valeur déjà encodée. */
    private static String texture(String tete) {
        String adresse = null;
        if (EMPREINTE.matcher(tete).matches()) adresse = "https://textures.minecraft.net/texture/" + tete.toLowerCase(Locale.ROOT);
        else if (tete.startsWith("http://") || tete.startsWith("https://")) adresse = tete;
        if (adresse == null) return tete;
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + adresse + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static Color couleur(String nom) {
        if (nom == null) return null;
        String n = nom.strip().toLowerCase(Locale.ROOT);
        if (n.startsWith("#") && n.length() == 7) {
            try {
                return Color.fromRGB(Integer.parseInt(n.substring(1), 16));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return COULEURS.get(n);
    }
}
