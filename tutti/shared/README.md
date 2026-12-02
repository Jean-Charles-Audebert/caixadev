# shared

Briques **techniques** communes aux services Node de Tutti.

Règles :
- **aucune donnée ni règle métier** (ni membres, ni instruments, ni contenu du site) ;
- **aucune dépendance npm** : uniquement les modules intégrés à Node, pour pouvoir être copié tel quel dans chaque image Docker ;
- importé par chemin relatif (`require("../../shared/...")`).
