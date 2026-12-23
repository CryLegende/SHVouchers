package org.Cry_Legende.sHVouchers;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Un bon lu dans bons/&lt;id&gt;.yml : son objet tout fait, ses conditions, son message, ses commandes et son effet.
 * Rien n'y change après le chargement : un rechargement construit de nouveaux bons.
 *
 * @param id               nom du fichier sans .yml, écrit dans l'objet
 * @param titre            nom simple (listes du staff, journal, messages)
 * @param modele           objet à la quantité 1, jamais donné tel quel : copié à chaque don
 * @param survieSeulement  null : la valeur de config.yml
 * @param mainSecondaire   null : la valeur de config.yml
 * @param unSeulParAppui   le bouton gardé enfoncé n'en utilise qu'un : il faut le relâcher pour le suivant
 * @param messagePret      message déjà mis en forme quand il n'a aucune valeur à remplacer, sinon null
 * @param tirage           null : pas de {montant}
 * @param son              null : aucun son
 * @param feu              null : pas de feu d'artifice
 */
record Bon(
        String id,
        String titre,
        ItemStack modele,
        Boolean survieSeulement,
        Boolean mainSecondaire,
        boolean confirmation,
        boolean unSeulParAppui,
        String permissionRequise,
        List<String> refusSiPermission,
        String messageRefus,
        String message,
        Component messagePret,
        List<String> commandes,
        Tirage tirage,
        Son son,
        FeuArtifice feu) {

    /** Un nouvel exemplaire du bon. */
    ItemStack objet(int quantite) {
        ItemStack objet = modele.clone();
        objet.setAmount(Math.max(1, quantite));
        return objet;
    }

    /** Montant tiré au hasard entre min et max (compris), de pas en pas à partir de min. */
    record Tirage(long min, long max, long pas) {
        long tirer() {
            long crans = (max - min) / pas;
            return min + pas * ThreadLocalRandom.current().nextLong(crans + 1);
        }
    }

    record Son(Sound son, float volume, float hauteur) {
    }

    record FeuArtifice(FireworkEffect.Type forme, List<Color> couleurs) {
    }
}
