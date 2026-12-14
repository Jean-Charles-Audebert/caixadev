# Tutti — espace membres pour ensembles musicaux

Application (PWA) pour les associations musicales : trombinoscope et profils, rôles et commissions
par saison, cotisations, agenda (répétitions, prestations, réponses de présence, covoiturage, météo),
parc d'instruments (attributions, signalements, réparations), prêt de matériel lumière, costumes,
trésorerie (écritures, justificatifs, défraiements), Tour (clients, devis, factures), tableau de bord
de gestion, journal des modifications et d'activité, notifications (e-mail et push) et invitations.

Copie indépendante de l'appli membres développée pour une batucada, rendue **configurable** :
rien de propre à un ensemble n'est écrit dans le code.

## Organisation servie

Tout ce qui dépend de l'ensemble vit dans `api/src/config/organisation.js` :

| Élément | Exemple (préréglage `batucada-exemplo`) |
|---|---|
| Nom, nom court, couleurs | Batucada Exemplo, vert d'eau |
| Pupitres (clé, libellé, préfixe des codes) | Surdo 1 `S1`, Caixa `CX`, Tamborim `TB`… |
| Types de réparation | changer la peau, lumières, autre |
| Module lumière (facultatif) | types d'équipement, kit et questionnaire par pupitre |
| Jeu de démonstration | parc fictif, répartition des membres, pupitres des profils |

Choix de l'organisation au démarrage de l'API :
- `ORG_PRESET=<nom>` : un préréglage du fichier ;
- `ORG_CONFIG_FILE=/chemin/organisation.json` : un fichier JSON complet, de même forme.

Le navigateur reçoit l'identité par `GET /api/config` (sans secret) ; le logo par défaut
(`/api/brand/logo.svg`) est généré à partir du nom et des couleurs. Le nom de l'appli installée
(manifeste PWA) se règle à la construction : `VITE_APP_NAME`, `VITE_APP_SHORT_NAME`, `VITE_THEME_COLOR`.

## Démo publique

`DEMO_MODE=true` et `DEMO_PUBLIC=true` :
- profils de démonstration accessibles **sans code** ;
- envoi de fichiers désactivé : photos, justificatifs (contenu non modéré) ;
- aucun e-mail envoyé ;
- données remises à zéro chaque nuit (`DEMO_RESET_HOUR`, heure locale `TZ`) ;
- secrets de session éphémères si aucun n'est fourni.

En production : `https://tutti.caixadev.dev` (services `tutti-*` de `docker-compose.prod.yml`,
base dédiée sur un réseau interne, sans accès à la plateforme ni à Internet).

## Développement

```bash
# API (Node 22) : copier api/.env.example en api/.env.local
cd tutti/api && npm ci && npm run dev
# Front : http://localhost:5174 (proxy /api vers le port 5100)
cd tutti/web && npm ci && npm run dev
# Tests (base PostgreSQL dédiée)
cd tutti/api && TEST_DB_NAME=tutti_test npm test
```

Images Docker, construites depuis `tutti/` :
`docker build -f api/Dockerfile .` et `docker build -f web/Dockerfile .`
