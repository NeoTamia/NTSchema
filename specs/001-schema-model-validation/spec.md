# Feature Specification: Modèle de schéma, écriture JSON Schema et validation de données génériques

**Feature Branch**: `spec/001-schema-model-validation` (depuis `main`)

**Created**: 2026-12-01

**Status**: Draft

**Input**: User description: découpage de la feuille de route NTConfig (`NTConfig/docs/roadmap.md`, spec A). Bibliothèque autonome, utilisable hors NTConfig et hors night-config, qui décrit la forme attendue d'une donnée arborescente, l'écrit en JSON Schema dans le dialecte choisi (draft-07 par défaut, 2020-12 en option) et valide des données génériques en produisant un rapport précis (chemin, motif, attendu, trouvé). Un module séparé fournit une API idiomatique pour Kotlin.

## Rôle de cette spec dans l'ensemble

Cette spec définit le **contrat partagé** utilisé par NTConfig : le modèle de schéma et le format du rapport de validation. Les specs NTConfig `001-editor-schema` et `002-config-validation` y renvoient sans le redéfinir. Toute évolution de ce contrat se fait ici.

## Clarifications

### Session 2026-12-01

- Q: Qui fixe la gravité d'une anomalie (notamment « clé inconnue ») ? → A: Des gravités par défaut alignées sur JSON Schema (clé inconnue = erreur, entier attendu/décimal trouvé = avertissement), modifiables par catégorie via les options de validation.
- Q: La liste des catégories d'anomalie est-elle fermée ou ouverte aux intégrateurs ? → A: Ouverte : une catégorie est un code texte stable ; le core fournit ses constantes, les intégrateurs déclarent les leurs ; plus de catégorie générique « personnalisée ».
- Q: Comment décrire une date-heure ou une heure sans décalage horaire ? → A: Formats « date-heure locale » et « heure locale » du modèle, écrits en `pattern` strict et validés par ce même motif (catégorie « format invalide ») ; `date-time` et `time` restent RFC 3339 stricts.
- Q: Quand une forme est-elle écrite en définition partagée plutôt qu'en ligne ? → A: Toujours pour une définition nommée (même utilisée une seule fois) ; automatiquement, sous un nom généré déterministe, pour une même instance anonyme utilisée au moins deux fois ; jamais par simple égalité structurelle.
- Q: Comment s'écrit le chemin d'une anomalie sous forme de texte ? → A: En JSONPath RFC 9535 par défaut, forme pointée quand elle est permise (`$.servers[2].port`, `$['view-distance']`, `$['a.b'].port`, racine `$`), plus un rendu en chemin normalisé RFC 9535 (`$['servers'][2]['port']`).

## Acteurs

- **Développeur intégrateur** (NTConfig en premier lieu) : produit un modèle de schéma à partir de ses propres métadonnées, l'écrit pour l'éditeur et l'utilise pour valider des données.
- **Développeur tiers** : décrit à la main la forme d'une donnée (fichier de configuration, charge utile) sans dépendre de NTConfig.
- **Développeur Kotlin** : veut décrire un schéma avec une syntaxe concise et idiomatique.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Décrire une forme et l'écrire en JSON Schema (Priority: P1)

Un développeur décrit, via une API de construction, la forme attendue d'une donnée : objets avec propriétés, types scalaires, énumérations, listes, dictionnaires, valeurs nulles autorisées ou non, descriptions, valeurs par défaut et contraintes. Il obtient le schéma JSON correspondant en draft-07, sous forme de texte JSON prêt à être écrit dans un fichier et sous forme d'arbre générique (dictionnaires, listes, scalaires).

**Why this priority**: C'est la brique dont dépend la génération de schéma pour l'éditeur dans NTConfig, et la démonstration la plus directe de la bibliothèque.

**Independent Test**: Dans un projet ne dépendant que du module principal, construire un modèle couvrant chaque type et chaque contrainte, l'écrire, et comparer la sortie à un fichier de référence ; vérifier que le texte produit est accepté par un validateur de méta-schéma draft-07.

**Acceptance Scenarios**:

1. **Given** un objet avec une propriété texte, une propriété entière bornée, une propriété énumérée et une liste de textes, **When** le modèle est écrit, **Then** la sortie est un schéma draft-07 valide qui exprime exactement ces types, bornes et valeurs autorisées.
2. **Given** un objet déclaré fermé, **When** il est écrit, **Then** les propriétés non déclarées sont interdites, sauf les noms explicitement autorisés en plus (ex. la clé `$schema`).
3. **Given** un dictionnaire à clés textuelles dont les valeurs ont une forme donnée, **When** il est écrit, **Then** toute clé est acceptée et chaque valeur doit respecter cette forme.
4. **Given** une propriété avec une description multiligne formatée, **When** elle est écrite, **Then** la sortie contient une description texte et une description formatée que VS Code affiche au survol.
5. **Given** une propriété qui accepte l'absence de valeur, **When** elle est écrite, **Then** la valeur nulle est acceptée ; sans cette option, elle ne l'est pas.
6. **Given** deux écritures successives du même modèle, **When** les sorties sont comparées, **Then** elles sont identiques octet pour octet (ordre des propriétés stable).

---

### User Story 2 - Valider des données génériques et obtenir un rapport précis (Priority: P1)

Un développeur valide une donnée arborescente générique (dictionnaires, listes, textes, nombres, booléens, nul) contre un modèle de schéma et obtient un rapport listant toutes les anomalies, chacune avec son chemin complet, sa catégorie, sa gravité, la valeur attendue, la valeur trouvée et un message lisible.

**Why this priority**: Le format de ce rapport est le contrat repris par la validation NTConfig ; il doit être stable avant que NTConfig ne s'en serve.

**Independent Test**: Préparer une donnée contenant une anomalie de chaque catégorie à des profondeurs variées (dont dans des éléments de liste), valider, et comparer le rapport à une liste attendue.

**Acceptance Scenarios**:

1. **Given** une donnée où l'élément d'index 2 de `servers` a `port: "abc"`, **When** elle est validée contre un modèle exigeant un entier, **Then** le rapport contient une anomalie « type incorrect » au chemin `$.servers[2].port`, attendu « entier », trouvé `"abc"`.
2. **Given** une donnée comportant N anomalies indépendantes, **When** elle est validée, **Then** le rapport en contient exactement N.
3. **Given** une donnée conforme, **When** elle est validée, **Then** le rapport est vide et indique un succès.
4. **Given** une valeur hors énumération, **When** elle est validée, **Then** l'anomalie liste les valeurs autorisées.
5. **Given** une propriété texte au format date et la valeur `"2026-13-01"`, **When** elle est validée, **Then** le rapport contient une anomalie « format invalide » indiquant le format attendu.
6. **Given** la valeur décimale `25565.0` pour une propriété entière, **When** elle est validée, **Then** le rapport contient un **avertissement** (et non une erreur) « entier attendu, décimal trouvé », et le rapport reste globalement en succès si c'est la seule anomalie.
7. **Given** une clé contenant un point ou un crochet (ex. `a.b`), **When** une anomalie est rapportée sous cette clé, **Then** le chemin affiché la distingue sans ambiguïté d'une imbrication : `$['a.b'].port` (clé de premier niveau nommée `a.b`), et non `$.a.b.port` (clés `a`, puis `b`, puis `port`).
8. **Given** une propriété absente d'une donnée, **When** elle est validée, **Then** aucune anomalie n'est produite ; seule une valeur **présente et nulle** pour une propriété qui n'accepte pas l'absence produit l'anomalie « valeur manquante ».

---

### User Story 3 - Choisir le dialecte 2020-12 (Priority: P2)

Un développeur écrit le même modèle en 2020-12 au lieu de draft-07, pour bénéficier des outils qui le gèrent (yaml-language-server notamment). Seule la forme écrite change.

**Why this priority**: Prépare l'évolution sans réécrire la génération ; utile surtout pour le YAML. draft-07 reste le défaut parce que le service JSON intégré à VS Code ne gère pas correctement 2020-12.

**Independent Test**: Écrire un modèle couvrant références, tuples et contraintes dans les deux dialectes ; vérifier chaque sortie contre le méta-schéma de son dialecte et vérifier que la validation d'un jeu de données donne le même résultat avec les deux sorties dans un validateur tiers.

**Acceptance Scenarios**:

1. **Given** un modèle contenant des définitions partagées, **When** il est écrit en draft-07 puis en 2020-12, **Then** chaque sortie utilise le mot-clé de définitions et de déclaration de dialecte propre à sa version.
2. **Given** aucun dialecte précisé, **When** le modèle est écrit, **Then** draft-07 est utilisé.
3. **Given** un même jeu de données, **When** il est validé par un validateur tiers contre chacune des deux sorties, **Then** les deux verdicts sont identiques.

---

### User Story 4 - Définitions partagées et formes récursives (Priority: P2)

Un développeur réutilise une même forme à plusieurs endroits et décrit des formes récursives (une section qui contient des sections du même type). L'écriture produit des références au lieu de dupliquer, et la validation se termine sur des données profondément imbriquées.

**Why this priority**: Indispensable pour les modèles de configuration réels générés par NTConfig (sections réutilisées, arbres).

**Independent Test**: Décrire un nœud récursif, l'écrire, vérifier la présence d'une référence et l'absence de duplication ; valider une donnée imbriquée sur 50 niveaux.

**Acceptance Scenarios**:

1. **Given** une forme utilisée à trois endroits, **When** le modèle est écrit, **Then** elle apparaît une seule fois en définition et trois fois en référence.
3. **Given** une définition nommée utilisée une seule fois, **When** le modèle est écrit, **Then** elle apparaît en définition et est référencée.
4. **Given** deux formes anonymes distinctes mais identiques, **When** le modèle est écrit, **Then** chacune est écrite en ligne.
2. **Given** une forme récursive, **When** le modèle est écrit puis utilisé pour valider une donnée imbriquée, **Then** l'écriture et la validation se terminent et les anomalies portent leur chemin complet.

---

### User Story 5 - API idiomatique Kotlin (Priority: P3)

Un développeur Kotlin décrit un schéma avec une syntaxe déclarative concise (blocs imbriqués, paramètres nommés), dans un module séparé qui s'appuie sur le module principal.

**Why this priority**: Confort pour les utilisateurs Kotlin, sans imposer le runtime Kotlin aux autres.

**Independent Test**: Décrire le même schéma via l'API principale et via l'API Kotlin ; les deux sorties écrites sont identiques.

**Acceptance Scenarios**:

1. **Given** le même schéma décrit avec les deux API, **When** les deux sont écrits, **Then** les sorties sont identiques.
2. **Given** un projet qui n'utilise que le module principal, **When** ses dépendances sont résolues, **Then** le runtime Kotlin n'en fait pas partie.

---

### Edge Cases

- Bornes aux limites des entiers 64 bits (ex. 9223372036854775807) : écrites exactement, sans arrondi par un passage en décimal.
- Nombres très grands ou en notation scientifique, distinction entier/décimal pour les valeurs numériques entières écrites sous forme décimale.
- Textes contenant des caractères à échapper en JSON (guillemets, retours à la ligne, caractères de contrôle, Unicode hors plan de base).
- Motif de texte invalide déclaré dans le modèle : rejeté à la construction du modèle, pas à la validation. Un motif hors de la liste blanche des constructions communes ECMA-262/Java (construction Java sans équivalent : `\A`, quantificateur possessif, groupe atomique…) l'est aussi, avec le nom de la construction refusée.
- Bornes incohérentes (min > max) : rejetées à la construction du modèle.
- Valeur par défaut qui ne respecte pas la forme déclarée : rejetée à la construction du modèle.
- Données contenant des types hors du modèle générique (objet arbitraire) : rapportées comme « type incorrect » avec le nom du type trouvé, sans exception.
- Donnée cyclique (une liste qui se contient elle-même) : détectée, rapportée, sans boucle infinie.
- Date-heure locale `2026-02-31T10:00:00` : acceptée (le motif ne vérifie pas le calendrier), comme par un validateur tiers ; `2026-13-01T10:00:00` est un « format invalide ». Une date-heure standard sans décalage est un « format invalide ». Un saut de ligne final (`2026-01-01T10:00\n`) est un « format invalide » : le motif est ancré sur la fin du texte, comme dans un éditeur.
- Clés vides, clés contenant `.`, `[`, `]`, `-`, des apostrophes ou des guillemets dans les chemins : notation entre crochets avec échappement RFC 9535 (`$['']`, `$['it\'s']`).
- Très grand nombre d'anomalies : le rapport reste complet.

## Requirements *(mandatory)*

### Functional Requirements

**Modèle et construction**

- **FR-001**: La bibliothèque DOIT permettre de décrire : texte, entier, décimal, booléen, nul, énumération de valeurs, objet (propriétés nommées et ordonnées), liste (forme des éléments), ensemble (liste sans doublons), tuple (formes positionnelles), dictionnaire à clés textuelles (forme des valeurs), et forme libre (« n'importe quelle valeur »).
- **FR-002**: Chaque forme DOIT pouvoir porter : titre, description texte, description formatée, valeur par défaut, exemples, indication « valeur nulle acceptée » et indication « obsolète ».
- **FR-003**: Un objet DOIT pouvoir être déclaré fermé (propriétés non déclarées interdites), ouvert, ou typé (propriétés non déclarées soumises à une forme), et lister des noms de propriétés autorisés en plus lorsqu'il est fermé.
- **FR-004**: Les contraintes suivantes DOIVENT être exprimables : bornes numériques inclusives et exclusives (exactes jusqu'aux limites des entiers 64 bits et au-delà), multiple de, format de texte (date, heure, date-heure, adresse, adresse électronique, identifiant unique, au sens strict de leur RFC : heure et date-heure avec décalage horaire ; plus date-heure locale et heure locale, sans décalage), motif de texte, longueur minimale/maximale de texte, taille minimale/maximale de liste.
- **FR-005**: Le modèle DOIT prendre en charge des définitions nommées réutilisables et des références vers elles, y compris récursives.
- **FR-006**: La construction DOIT rejeter, avec un message explicite, un modèle incohérent : motif invalide ou hors de la liste blanche des constructions ECMA-262/Java (le message nomme la construction refusée), bornes inversées, valeur par défaut non conforme, référence vers une définition inexistante.
- **FR-007**: Le modèle construit DOIT être immuable.
- **FR-008**: Le modèle DOIT permettre d'attacher des mots-clés d'extension nommés (ex. métadonnées propres à un éditeur) qui sont recopiés tels quels à l'écriture.
- **FR-009**: Les formats « date-heure locale » et « heure locale » DOIVENT être écrits sous forme de motif de texte strict (champs bornés : mois 01–12, jour 01–31, heure 00–23, etc.), et validés par ce même motif, sans contrôle calendaire supplémentaire ; une valeur non conforme est rapportée en « format invalide » avec le format attendu. Les formats standard restent validés selon leur RFC.

**Écriture**

- **FR-010**: La bibliothèque DOIT écrire un modèle en JSON Schema draft-07 (défaut) et 2020-12.
- **FR-011**: Le choix du dialecte NE DOIT changer que les mots-clés écrits (déclaration de dialecte, définitions, tuples, etc.), jamais les contraintes exprimées.
- **FR-012**: L'écriture DOIT produire au choix un texte JSON indenté ou un arbre générique (dictionnaires, listes, scalaires).
- **FR-013**: La description formatée DOIT être écrite sous le mot-clé reconnu par VS Code pour l'affichage formaté au survol, en plus de la description texte.
- **FR-014**: La sortie DOIT être déterministe : même modèle, même dialecte, même texte.
- **FR-015**: Toute définition nommée DOIT être écrite en définition et référencée à chaque usage, même si elle n'est utilisée qu'une fois. Une même instance de forme anonyme utilisée au moins deux fois DOIT être extraite automatiquement en définition, sous un nom généré de façon déterministe (même modèle, même nom) et sans collision avec les noms explicites ; deux formes anonymes distinctes mais structurellement identiques restent écrites en ligne.
- **FR-016**: L'indication « obsolète » DOIT être écrite en draft-07 sous le mot-clé d'extension reconnu par VS Code pour afficher un message d'obsolescence, et en 2020-12 sous le mot-clé standard en plus de ce message.

**Validation et rapport (contrat partagé)**

- **FR-020**: La bibliothèque DOIT valider une donnée générique (dictionnaires à clés textuelles, listes, textes, nombres, booléens, nul) contre un modèle et retourner un rapport, sans lever d'exception pour une donnée non conforme.
- **FR-021**: Le rapport DOIT contenir toutes les anomalies détectées, dans l'ordre de parcours de la donnée.
- **FR-022**: Chaque anomalie DOIT porter : un chemin (suite de segments, chacun clé ou index), une catégorie, une gravité (erreur ou avertissement), la valeur attendue (texte lisible), la valeur trouvée, et un message lisible en anglais.
- **FR-023**: Les catégories DOIVENT former un ensemble ouvert : une catégorie est identifiée par un code texte stable, le core fournit au minimum valeur manquante (nul pour une forme qui ne l'accepte pas), clé inconnue, type incorrect, hors bornes, format invalide, motif non respecté, longueur incorrecte, taille incorrecte, doublon, valeur hors énumération et entier attendu/décimal trouvé (avertissement), et un intégrateur DOIT pouvoir déclarer ses propres catégories (ex. `ntconfig:precision-loss`) sans modification du core. Ajouter une catégorie au core n'est pas une rupture du contrat.
- **FR-024**: Le chemin DOIT avoir une représentation textuelle par défaut qui est une expression JSONPath valide (RFC 9535) désignant exactement la valeur : racine `$`, index `[2]`, forme pointée `.nom` lorsque le nom respecte la syntaxe abrégée de RFC 9535 (lettres, chiffres et `_`, sans chiffre en tête ; non-ASCII permis), sinon notation entre crochets et apostrophes avec l'échappement de RFC 9535 (ex. `$.servers[2].port`, `$['view-distance']`, `$['a.b'].port`, `$['']`). Le chemin DOIT aussi fournir sa forme normalisée RFC 9535 (crochets partout : `$['servers'][2]['port']`).
- **FR-025**: Une propriété absente de la donnée NE DOIT PAS produire d'anomalie ; l'obligation de présence n'est pas une notion du modèle.
- **FR-026**: Le rapport DOIT indiquer un succès global si et seulement s'il ne contient aucune anomalie de gravité « erreur ».
- **FR-027**: Les intégrateurs DOIVENT pouvoir construire eux-mêmes des anomalies et des rapports au même format, et fusionner plusieurs rapports, pour y ajouter leurs propres vérifications.
- **FR-028**: La validation DOIT se terminer sur les modèles récursifs et sur les données cycliques.
- **FR-029**: Chaque catégorie DOIT avoir une gravité par défaut alignée sur le verdict JSON Schema du schéma écrit : erreur pour toute anomalie qui rend la donnée invalide selon JSON Schema (dont « clé inconnue »), avertissement pour « entier attendu, décimal trouvé » (que JSON Schema accepte comme entier). Les options de validation DOIVENT permettre de remplacer la gravité d'une catégorie donnée (ex. « clé inconnue » en avertissement), sans modifier le modèle ; SC-002 se mesure avec les gravités par défaut.

**Distribution**

- **FR-030**: Le module principal NE DOIT exiger aucune bibliothèque à l'exécution, y compris le runtime d'un autre langage que celui de la plateforme.
- **FR-031**: L'API Kotlin DOIT être livrée dans un module séparé qui dépend du module principal.

### Key Entities

- **Forme (nœud de schéma)** : description d'une valeur attendue (type, contraintes, métadonnées). Immuable.
- **Définition** : forme nommée (explicitement, ou automatiquement pour une instance anonyme réutilisée), réutilisable, cible de références.
- **Dialecte** : version JSON Schema visée à l'écriture (draft-07, 2020-12).
- **Chemin** : suite de segments clé/index menant à une valeur dans la donnée ; rendu texte en JSONPath RFC 9535 (forme abrégée par défaut, forme normalisée sur demande).
- **Catégorie** : code texte stable identifiant la nature d'une anomalie ; ensemble ouvert (catégories du core + catégories déclarées par les intégrateurs), chacune avec une gravité par défaut.
- **Anomalie** : chemin, catégorie, gravité, attendu, trouvé, message.
- **Rapport de validation** : liste ordonnée d'anomalies, succès global, fusionnable.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % des schémas produits par la suite de tests sont acceptés par le méta-schéma officiel de leur dialecte.
- **SC-002**: Pour 100 % des jeux de données de test, le verdict (conforme / non conforme) de la bibliothèque est identique à celui d'un validateur JSON Schema tiers de référence appliqué au schéma écrit.
- **SC-003**: Pour un jeu de données contenant N anomalies indépendantes, le rapport en contient exactement N, chacune avec le bon chemin.
- **SC-004**: Le module principal a zéro dépendance d'exécution.
- **SC-005**: Un développeur tiers décrit, écrit et utilise pour valider un schéma de configuration d'une vingtaine de clés en moins de 15 minutes à partir de la documentation et d'un exemple.
- **SC-006**: La validation d'une donnée de 10 000 valeurs se termine en moins de 100 ms sur une machine de développement courante.

## Assumptions

- Les intégrateurs (NTConfig) traduisent leurs propres métadonnées en modèle de schéma ; la bibliothèque ne lit aucune annotation ni classe.
- Le validateur de référence pour SC-002 est un outil de test uniquement, jamais une dépendance de la bibliothèque.
- Les messages du rapport sont en anglais ; la traduction éventuelle est à la charge de l'intégrateur à partir de la catégorie et des valeurs.
- Le module principal est écrit dans le langage de la plateforme (Java), pour satisfaire FR-030 et rester cohérent avec le cœur de NTConfig ; l'API Kotlin est une surcouche.

### Hors périmètre

- Lire ou interpréter un JSON Schema tiers (le schéma est produit, pas consommé).
- Les mots-clés de composition conditionnelle et de polymorphisme (`if/then/else`, `oneOf` à discriminant, `dependentRequired`, `unevaluatedProperties`, `$dynamicRef`) dans cette première version.
- L'obligation de présence d'une propriété (`required`).
- Les dialectes draft-04 et 2019-09.
- Les numéros de ligne dans les anomalies (la donnée générique n'en porte pas).
- La génération de schéma à partir de classes par réflexion (c'est le rôle des intégrateurs, comme NTConfig).
