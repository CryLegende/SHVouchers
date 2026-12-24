package org.Cry_Legende.sHVouchers;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LecteurBonTest {

    private static String jar(String nom) throws IOException {
        try (InputStream in = LecteurBonTest.class.getResourceAsStream("/" + nom)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Un code § fait lever à MiniMessage une erreur qui n'est pas une IllegalArgumentException : elle doit être nommée au chargement. */
    @Test
    void unCodeCouleurDuJeuEstRefuseAuChargement() {
        RuntimeException brute = assertThrows(RuntimeException.class, () -> MiniMessage.miniMessage().deserialize("§cBon {montant}"));
        assertFalse(brute instanceof IllegalArgumentException);
        IllegalArgumentException dite = assertThrows(IllegalArgumentException.class, () -> LecteurBon.texte("§cBon {montant}", "message"));
        assertTrue(dite.getMessage().startsWith("message : texte illisible"), dite.getMessage());
        assertDoesNotThrow(() -> LecteurBon.texte("<red>Bon {montant} <pas-une-balise>", "message"));
        assertDoesNotThrow(() -> LecteurBon.texte("", "message"));
    }

    @Test
    void unBonQuiNeDonneraitRienEstRefuse() {
        Bon.Tirage tirage = new Bon.Tirage(1, 10, 1);
        assertThrows(IllegalArgumentException.class, () -> LecteurBon.controler(List.of(), null));
        assertThrows(IllegalArgumentException.class, () -> LecteurBon.controler(List.of(" "), null));
        assertThrows(IllegalArgumentException.class, () -> LecteurBon.controler(List.of("eco give {joueur} {montant}"), null));
        assertDoesNotThrow(() -> LecteurBon.controler(List.of("eco give {joueur} {montant}"), tirage));
        assertDoesNotThrow(() -> LecteurBon.controler(List.of("rc spawner1 {joueur}"), null));
    }

    @Test
    void unFichierIllisibleDitSaLigneEtLeProbleme(@TempDir Path dossier) throws IOException {
        Path f = dossier.resolve("vip.yml");
        Files.writeString(f, "titre: \"VIP\"\nobjet:\n  materiau: paper\n  nom: \"VIP\n");
        InvalidConfigurationException e = assertThrows(InvalidConfigurationException.class, () -> FichierConfig.lire(f));
        assertEquals("ligne 4 : un guillemet ouvert et jamais refermé", SHVouchers.detail(e));
    }

    @Test
    void uneOptionMalEcriteEstDite() throws IOException {
        String modele = jar("modele-bon.yml");
        List<String> avis = LecteurBon.avis("bons/x.yml", """
                titre: "X"
                objet:
                  materiau: paper
                  brillence: true
                conditions:
                  confirmation: 5
                comandes:
                  - "give {joueur} stone"
                """, modele);
        assertEquals(3, avis.size(), avis.toString());
        assertEquals("bons/x.yml, ligne 4 : l'option « objet.brillence » n'existe pas, vouliez-vous écrire « brillance » ?", avis.get(0));
        assertEquals("bons/x.yml, ligne 6 : « conditions.confirmation » attend true ou false.", avis.get(1));
        assertEquals("bons/x.yml, ligne 7 : l'option « comandes » n'existe pas, vouliez-vous écrire « commandes » ?", avis.get(2));
    }

    @Test
    void unMessageIllisibleReprendLeTexteDuJar() throws Exception {
        YamlConfiguration jar = new YamlConfiguration();
        jar.loadFromString(jar("messages.yml"));
        YamlConfiguration messages = new YamlConfiguration();
        messages.loadFromString("confirmation: \"\\u00A7cEncore un clic\"\nrefus:\n  survie: \"<red>Survie\"\n");
        messages.setDefaults(jar);
        List<String> problemes = new ArrayList<>();
        LecteurBon.verifierTextes(messages, "messages.yml", problemes);
        assertEquals(1, problemes.size(), problemes.toString());
        assertTrue(problemes.getFirst().startsWith("messages.yml confirmation : texte illisible"), problemes.getFirst());
        assertEquals(jar.getString("confirmation"), messages.getString("confirmation"));
        assertEquals("<red>Survie", messages.getString("refus.survie"));

        List<String> usine = new ArrayList<>();
        LecteurBon.verifierTextes(jar, "messages.yml", usine);
        assertEquals(List.of(), usine);
    }

    @Test
    void lesBonsDExempleSontSansFaute() throws IOException {
        String modele = jar("modele-bon.yml");
        for (String bon : List.of("bons/coffre-surprise.yml", "bons/diamants.yml", "bons/vitesse.yml", "modele-bon.yml")) {
            assertEquals(List.of(), LecteurBon.avis(bon, jar(bon), modele));
        }
    }

    /** Chaque option du modèle est expliquée en tête de config.yml, la seule aide du staff pour écrire un bon. */
    @Test
    void chaqueOptionEstExpliquee() throws Exception {
        String aide = jar("config.yml");
        YamlConfiguration modele = new YamlConfiguration();
        modele.loadFromString(jar("modele-bon.yml"));
        for (String chemin : modele.getKeys(true)) {
            String cle = chemin.substring(chemin.lastIndexOf('.') + 1);
            assertTrue(aide.contains(" " + cle + ":"), chemin + " manque dans l'en-tête de config.yml");
        }
    }
}
