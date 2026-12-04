package org.Cry_Legende.sHVouchers;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Map;
import java.util.Set;

/**
 * Tout ce qui est lu dans les fichiers, d'un bloc : un rechargement remplace l'ensemble en une fois, les écouteurs
 * (plusieurs fils à la fois) lisent toujours un état complet.
 *
 * @param bons      bons par identifiant en minuscules, dans l'ordre des fichiers
 * @param materiaux matières des bons, actuels et passés : les seules que la conversion regarde
 */
record Reglages(
        boolean survieSeulement,
        boolean mainSecondaire,
        long delaiConfirmationMs,
        String journal,
        Bon.Son sonRefus,
        Bon.Son sonMenuDon,
        Bon.Son sonMenuPage,
        Set<String> interdits,
        Material menuPagePrecedente,
        Material menuPageSuivante,
        YamlConfiguration messages,
        Map<String, Bon> bons,
        Set<Material> materiaux) {
}
