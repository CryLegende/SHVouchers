<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHVouchers

*Bons qu'un joueur utilise d'un clic droit pour recevoir une récompense, chacun réglé dans son propre fichier.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Un bon est un objet (teinture, cloche, tête peinte…) qu'un joueur utilise d'un clic droit, où qu'il soit (même en zone protégée) : le bon disparaît de sa main et ses commandes partent par la console (grade, argent, expérience, boost, box…). Chaque bon est un fichier de `bons/`, son identifiant est le nom du fichier.

Utilisé sur : **Opale**.

## Un bon

- **Objet** : matière, nom et description en MiniMessage, brillance, modèle d'un pack de ressources, info-bulle masquée ou lignes du jeu cachées, garniture d'armure, texture de tête.
- **Conditions** : mode survie seulement, main principale seulement, confirmation en deux clics (délai réglable), un seul bon par appui (`un-seul-par-appui`), permission requise, refus si le joueur a déjà une permission (déjà le grade).
- **Récompense** : un message, un montant tiré au hasard entre deux bornes de pas en pas (`{montant}`), des commandes lancées par la console au tick suivant.
- **Effet** : un son pour le joueur seul, un feu d'artifice sans dégâts.
- Une ligne de journal par bon utilisé, réglée une seule fois dans `config.yml` (par exemple vers SHLogs).

Un bon ne sert d'ingrédient nulle part : établi, fabricant automatique, enclume, table de forgeron, meule, métier à tisser, table de cartographie, tailleur de pierre, alambic (liste réglable). Il ne se pose pas et ne s'utilise pas comme l'objet du jeu, ni sur un cadre, un support d'armure ou une créature, ni dans un distributeur (un dropper le pose normalement).

## Le clic droit

- **Clic gardé enfoncé** : le jeu répète le clic toutes les 200 ms, un joueur ouvre donc une pile de bons en restant appuyé. Avec `conditions.un-seul-par-appui: true` dans le fichier du bon (un élixir, par exemple), un seul part : il faut relâcher le clic (350 ms) pour en utiliser un autre.
- **Blocs à inventaire** : un clic droit sur un coffre, un coffre piégé, un tonneau, un coffre de l'End, une boîte de Shulker, un entonnoir, un four… est pour le bloc, comme avec tout objet en main. Le bon n'est ni utilisé ni posé. Accroupi, le bon est utilisé. Rien ne change sur les autres blocs et en l'air.

## Un bon suit son fichier

Les bons déjà donnés deviennent le bon actuel, à la même quantité, quand leur fichier change (nom, description, brillance, matière…) et quand ils portent une marque plus ancienne : à la connexion (inventaire et coffre de l'End), à l'ouverture d'un coffre, à la fermeture d'un inventaire, au ramassage, et toutes les 30 secondes pour les joueurs en ligne. Un bon d'une marque plus ancienne pris en main est remplacé au clic droit. Les menus des plugins et l'objet tenu au curseur ne sont jamais touchés.

## Fils et performance

Le clic droit est traité sur le fil du joueur et sort tout de suite pour un objet sans marque (lecture de la marque sans copie des données de l'objet). L'état (confirmations en attente) est dans des structures concurrentes, les réglages sont remplacés d'un bloc au rechargement. Un bon utilisé coûte environ 0,1 ms au plugin, commandes non comprises ; `/shvouchers list` donne la valeur mesurée depuis le démarrage.

## Dépendances

- Aucune.

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shvouchers give <bon> [quantité] [joueur]` | `/voucher`, `/vouchers` | Donne des bons, à soi-même sans joueur, 100 piles au plus. Depuis la console : `voucher give <bon> <quantité> <joueur>`. | `shvouchers.admin.give` |
| `/shvouchers list` | `/voucher`, `/vouchers` | Liste les bons chargés, leur nombre d'utilisations depuis le démarrage et leur coût moyen. | `shvouchers.admin.list` |
| `/shvouchers info <bon>` | `/voucher`, `/vouchers` | Détail d'un bon : matière, conditions, tirage, commandes. | `shvouchers.admin.info` |
| `/shvouchers menu` | `/voucher`, `/vouchers` | Menu des bons : clic gauche pour un bon, clic droit pour une pile. | `shvouchers.admin.menu` |
| `/shvouchers reload` | `/voucher`, `/vouchers` | Relit `config.yml`, `messages.yml` et `bons/`. Un fichier illisible garde sa version précédente et le message donne le fichier et l'erreur. Aucune option ne demande de redémarrage. | `shvouchers.admin.reload` |

`/shvouchers` marche aussi depuis la console. Sans argument, il rappelle les sous-commandes que l'on a le droit d'utiliser.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shvouchers.admin` | Toute l'administration (parent des cinq permissions suivantes). | `op` |
| `shvouchers.admin.give` | `/shvouchers give`. | `op` |
| `shvouchers.admin.list` | `/shvouchers list`. | `op` |
| `shvouchers.admin.info` | `/shvouchers info`. | `op` |
| `shvouchers.admin.menu` | `/shvouchers menu`. | `op` |
| `shvouchers.admin.reload` | `/shvouchers reload`. | `op` |
| `shvouchers.bypass` | Utiliser un bon malgré `refus-si-permission` et `permission-requise`. | `op` |

Utiliser un bon ne demande aucune permission.

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHVouchers/
├── <a href="src/main/resources/config.yml">config.yml</a>          conditions, journal, usages interdits, sons ; en-tête = toutes les options d'un bon
├── <a href="src/main/resources/messages.yml">messages.yml</a>        messages du plugin
├── donnees.yml         tenu par le plugin : matières et noms de tous les bons déjà chargés
└── bons/               un fichier par bon, créé avec ces exemples au premier démarrage
    ├── <a href="src/main/resources/bons/diamants.yml">diamants.yml</a>
    ├── <a href="src/main/resources/bons/vitesse.yml">vitesse.yml</a>
    └── <a href="src/main/resources/bons/coffre-surprise.yml">coffre-surprise.yml</a>
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
