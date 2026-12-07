# Nabdh Campus (نبض) — radar de pannes réparti

> *Nabdh* signifie « pouls » : le pouls du campus.
> Les étudiants signalent une panne (projecteur, réseau, climatisation…). Le système **regroupe les signalements en incidents vivants**,
> **estime les cours impactés** et **recommande une salle de remplacement** proche. Les équipements qui tombent en panne sont
> détectés **tout seuls** grâce à leurs battements de cœur (UDP).

Mini-projet *Développement d'applications réparties* — LSI3, Faculté des Sciences de Sfax, 2026-2027.
**Projet réalisé en solo** (pas de binôme) par Chayma Bouassida.

![Tableau de bord](docs/screenshots/dashboard.png)

## L'idée en une minute

1. Plusieurs étudiants signalent le même problème dans la même salle : un seul **incident** est créé, son compteur augmente
   et sa **sévérité** monte (1-2 signalements : faible, 3-4 : moyenne, 5-9 : élevée, 10 et plus : critique).
2. Le serveur calcule les **cours affectés** (emploi du temps du jour, cours non terminés) et propose jusqu'à 3 **salles de remplacement** :
   libres sur le créneau, assez grandes, équipées du matériel en panne, sans autre incident, classées par distance à pied.
3. Tous les clients reçoivent les événements **en direct**, par trois canaux différents selon le besoin.
4. Un équipement qui n'émet plus pendant **3 battements** ouvre un incident automatiquement. S'il est confirmé par des étudiants
   de la même salle, les signalements fusionnent : panne confirmée = incident plus grave.

## Technologies réparties

| Technologie | Rôle dans Nabdh Campus | Où |
|---|---|---|
| **RMI** | Service distant `IIncidentService` (signaler, lister, prendre en charge, résoudre, analyser l'impact, lister les équipements). **Callbacks** `IClientCallback` : le serveur appelle les clients pour pousser les événements. | `common`, `server`, `client-gui` |
| **JNDI** | Deux annuaires : `jndi.properties` (fabrique du registre RMI) pour enregistrer et retrouver le service d'incidents, et `jndi-jms.properties` (fabrique ActiveMQ) pour retrouver la `ConnectionFactory` et le `Topic` JMS. | `server`, `common`, clients |
| **JMS** | Broker ActiveMQ **embarqué**. Le serveur publie chaque événement sur le Topic `nabdh.incidents`. Les clients s'abonnent avec un abonnement **durable** et un **sélecteur** (ex. `building = 'B' AND severityLevel >= 2`). | `server`, `client-core` |
| **TCP** | Salle opérateur multi-threads : un thread par technicien, numéro d'ordre de connexion, protocole texte, événements poussés, chat entre opérateurs. **Chiffrée en TLS.** | `server`, `client-core` |
| **UDP** | Les équipements envoient un datagramme `HB\|id\|salle\|CATEGORIE\|période` à chaque période. Après 3 battements manqués, un incident est ouvert. | `server`, `client-core` |

**Points d'excellence** : 5 technologies (plus de 2) · **SSL/TLS** (TLS 1.2/1.3, certificat épinglé côté client) · **Docker** (`docker-compose up`) ·
40 tests automatisés · interface graphique complète.

## Architecture

```mermaid
flowchart LR
    subgraph Clients
        G["Client graphique (Swing)"]
        O["Console opérateur"]
        D["Équipements simulés"]
    end
    subgraph Serveur
        R[("Registre RMI<br/>lié via JNDI")]
        M["IncidentManager<br/>regroupement, sévérité, impact"]
        B["Bus d'événements"]
        J[["Broker JMS<br/>ActiveMQ"]]
        T["Salle opérateur<br/>TCP + TLS"]
        U["Moniteur UDP<br/>battements"]
    end
    G -- "lookup JNDI puis appels RMI" --> R
    G -- "RMI" --> M
    M --> B
    B -- "callbacks RMI" --> G
    B -- "Topic JMS" --> J
    J -- "abonnement durable + sélecteur" --> G
    O -- "TCP + TLS" --> T
    T --> M
    B -- "EVENT poussés" --> T
    D -- "datagrammes UDP" --> U
    U -- "3 battements manqués = incident" --> M
```

**Pourquoi chaque technologie ?**

- **RMI** pour les *commandes* : appels typés, synchrones, avec des objets Java (`Incident`, `ImpactAssessment`) et des exceptions métier.
- **Callbacks RMI + JMS** pour les *notifications* : les callbacks mettent à jour l'écran immédiatement ; JMS est le canal **découplé** (le client
  n'a pas besoin du serveur RMI), **filtrable** (sélecteurs) et **durable** (alertes manquées livrées à la reconnexion).
- **TCP** pour la salle opérateur : session persistante et ordonnée, adaptée à un dialogue de commandes. TLS protège le canal.
- **UDP** pour les battements : légers, sans connexion, et la perte d'un datagramme n'est pas grave (on attend 3 battements).
- **JNDI** pour ne jamais coder les adresses en dur : noms logiques (`IncidentService`, `ConnectionFactory`, `IncidentTopic`).

## Structure du projet

```
nabdh-campus/
├── common/        modèles immuables et sérialisables, interfaces RMI, exception métier, constantes JMS
├── server/        catalogue du campus, IncidentManager, service RMI, broker JMS, salle opérateur TCP/TLS, moniteur UDP
├── client-core/   abonné JMS durable, client TCP/TLS, simulateur d'équipements UDP (sans interface)
├── client-gui/    interface graphique Swing (thème sombre FlatLaf)
├── docker/        Dockerfile du serveur
├── scripts/       démarrage (.sh / .bat), génération des certificats
├── docs/          captures d'écran
├── docker-compose.yml
└── pom.xml        projet Maven multi-modules
```

## Prise en main

Prérequis : **JDK 8 ou plus** et **Maven 3.6+**.

```bash
mvn clean install        # compile, lance les 40 tests, produit les jars
```

### 1. Démarrer le serveur

```bash
scripts/start-server.sh            # Windows : scripts\start-server.bat
```

ou à la main : `cd server` puis `mvn exec:java -Dnabdh.demoTime=MONDAY_09:30`.

> `nabdh.demoTime` fixe l'heure du campus (ici lundi 09h30) pour que l'emploi du temps soit actif quel que soit le jour réel.
> Sans cette option, l'heure réelle est utilisée.

Le serveur démarre : broker JMS (61616), moniteur UDP (9876), salle opérateur TCP/TLS (5000), registre RMI (1099) avec le service lié par JNDI.

### 2. Démarrer l'interface graphique

```bash
scripts/start-gui.sh localhost chayma      # Windows : scripts\start-gui.bat localhost chayma
```

### 3. Scénario de démonstration (3 minutes)

1. **Tableau de bord** : cliquer **Simuler 20 étudiants**. Les cartes de salles passent du vert à l'orange en pulsant,
   les signalements se regroupent en 5 incidents, la sévérité monte. Cliquer une salle : cours impactés et salles de remplacement.
2. **Alertes en direct (JMS)** : choisir *bâtiment B* et *Moyenne et plus*, **Appliquer le filtre** : la liste est aussitôt refiltrée et seules les nouvelles alertes correspondantes arrivent (le courtier applique le sélecteur).
   Fermer la fenêtre, générer des incidents depuis une autre fenêtre, rouvrir avec le même nom : les alertes manquées sont livrées (abonnement durable).
3. **Équipements (UDP)** : **Démarrer le parc simulé**, sélectionner un équipement, **Simuler une panne** : après 3 s il passe HORS LIGNE
   et le serveur ouvre un incident tout seul (visible sur le tableau de bord).
4. **Salle opérateur (TCP + TLS)** : **Se connecter** (le cadenas indique `TLSv1.3`), puis `LIST`, `WHO`, `DEVICES`.
   Ouvrir une 2ᵉ fenêtre avec un autre nom : `BROADCAST` et les événements poussés.

### Clients en ligne de commande

```bash
cd client-core
mvn exec:java -Dexec.args="studentB B"        # alertes JMS du bâtiment B uniquement
mvn exec:java -Dexec.args="chief ALL HIGH"    # tous les bâtiments, sévérité Élevée ou plus
mvn exec:java -Dexec.mainClass=com.nabdh.client.operator.OperatorConsole -Dexec.args="localhost 5000 alice"
mvn exec:java -Dexec.mainClass=com.nabdh.client.udp.FleetSimulator -Dexec.args="localhost 9876 1000 NET-B2 5 20"

cd ../server
mvn exec:java -Dexec.mainClass=com.nabdh.server.demo.ConsoleDemoClient          # test RMI de bout en bout
mvn exec:java -Dexec.mainClass=com.nabdh.server.demo.ConcurrencyDemo -Dexec.args=200   # 200 étudiants au même instant
```

### Plusieurs machines

- **Serveur** : `-Djava.rmi.server.hostname=<IP du serveur>` (sinon les stubs RMI pointent vers `localhost`).
- **Client graphique** : lancer avec `-Djava.rmi.server.hostname=<IP du client>` pour que le serveur puisse rappeler le client (callbacks RMI),
  et saisir l'IP du serveur au démarrage. L'adresse du broker JMS en est déduite (`-Dnabdh.jms.url=tcp://<IP>:61616` pour la forcer).

### Docker

```bash
docker compose up --build        # serveur complet dans un conteneur
```

Ports publiés : 1099 et 1100 (RMI), 61616 (JMS), 5000 (opérateurs, TLS), 9876/udp (battements). `NABDH_HOST=<IP> docker compose up` si les clients sont sur une autre machine.

### Options (propriétés système `-D...`)

| Option | Défaut | Effet |
|---|---|---|
| `nabdh.demoTime` | heure réelle | Heure du campus, ex. `MONDAY_09:30` |
| `nabdh.registryPort` / `nabdh.objectPort` | 1099 / 0 | Registre RMI / port des objets distants |
| `nabdh.jms` / `nabdh.jmsPort` | true / 61616 | Démarrer le broker embarqué / son port |
| `nabdh.jms.url` | `tcp://localhost:61616` | (clients) adresse du broker |
| `nabdh.operatorPort` | 5000 | Port de la salle opérateur |
| `nabdh.tls` | true | Chiffrer la salle opérateur (serveur **et** clients doivent avoir la même valeur) |
| `nabdh.udpPort` | 9876 | Port des battements |

## Protocole de la salle opérateur

Texte UTF-8, une commande par ligne. Réponses : une ligne (`OK …`, `ERR CODE message`) ou un bloc (`OK n`, n lignes, `END`).
Le serveur peut aussi pousser à tout moment `EVENT TYPE message` et `MSG|expéditeur|texte`.

| Commande | Effet |
|---|---|
| `HELLO nom` | S'identifier (obligatoire en premier, nom unique) |
| `LIST` | Incidents actifs : `INC\|id\|salle\|CATEGORIE\|SEVERITE\|STATUT\|rapports\|pris par` |
| `SHOW id` | Cours affectés et salles de remplacement |
| `ASSIGN id` / `RESOLVE id` | Prendre en charge / résoudre |
| `WHO` / `DEVICES` | Opérateurs connectés / équipements UDP |
| `BROADCAST texte` | Message aux autres opérateurs |
| `HELP` / `QUIT` | Aide / quitter |

## Choix de conception

- **Concurrence** : `IncidentManager` protège ses données par un `ReentrantReadWriteLock` (lectures simultanées, une seule écriture).
  Les événements sont publiés **après** la libération du verrou, par un thread dédié : un client lent ne bloque jamais les signalements.
  Preuve : 100 threads qui signalent en même temps produisent **un seul** incident de 100 signalements (test JUnit).
- **Callbacks RMI** : un thread par client dans `CallbackRegistry` ; un client mort est retiré automatiquement sans retarder les autres.
- **Salle opérateur** : chaque réponse est écrite **en un seul bloc sous verrou**, car le thread de session (réponses) et le thread du bus
  (événements poussés) écrivent sur la même socket. Nom d'opérateur réservé de façon atomique, lignes limitées à 1024 caractères,
  connexions inactives fermées après 5 min (30 s avant `HELLO`), 50 opérateurs maximum. La fabrique de sockets est injectable : le même
  serveur tourne en clair ou en TLS.
- **UDP** : la décision « équipement muet » est prise sous le verrou de l'équipement, l'ouverture de l'incident se fait **hors verrou**.
  Une seule alerte par panne.
- **Données immuables** : `Incident`, `Room`, `ImpactAssessment`… sont immuables et sérialisables, envoyés par copie via RMI.
- **Horloge injectable** (`CampusClock`) : permet la démo à n'importe quelle heure et rend la logique testable.
- **Dégradation douce** : si le broker JMS ne démarre pas (port occupé), le serveur continue sans JMS ; si TLS est demandé mais
  impossible à initialiser, la salle opérateur reste **fermée** plutôt que de se rabattre sur du clair.

## Sécurité

- **TLS 1.2/1.3** sur la salle opérateur. Le client ne fait confiance qu'au certificat du truststore fourni (épinglage) : un client qui ne
  connaît pas ce certificat, un client TLS 1.1 ou un client en clair sont refusés.
- Les certificats du dépôt sont des **certificats de démonstration auto-signés** (mot de passe `nabdh-demo`) ; `scripts/generate-keystores.sh` les régénère.
  En production, on utiliserait une vraie autorité et des secrets hors du dépôt.
- **Validation systématique des entrées** : noms, longueurs, catégories, salles connues ; datagrammes UDP bornés (taille, format, période, nombre d'équipements) ;
  sélecteurs JMS construits avec échappement des apostrophes.
- Limites assumées : UDP n'est pas authentifié (un équipement peut être usurpé), le broker JMS embarqué n'a pas de comptes, et les données sont en mémoire.

## Tests

`mvn test` lance **40 tests JUnit 5** :

- `IncidentManagerTest` : fusion des signalements, fenêtre glissante de 15 min, doublons, sévérité, cycle de vie, événements, tri, impact, 100 signalements simultanés.
- `RoomRecommenderTest` : équipement, capacité, disponibilité, salles bloquées, classement par distance.
- `HeartbeatMonitorTest` : datagrammes valides et invalides, 3 battements manqués = 1 incident, retour en ligne, fusion avec des signalements d'étudiants, borne du nombre d'équipements.
- `OperatorServerTest` : protocole complet sur de vraies sockets (workflow, erreurs, noms uniques, diffusion, événements poussés, ligne trop longue, `QUIT`).
- `SeverityTest`, `AlertFilterTest`.

Vérifications manuelles supplémentaires : JMS avec 3 abonnés et sélecteurs, abonné durable hors ligne puis reconnecté (12 alertes livrées, aucune fuite d'un autre bâtiment),
40 opérateurs TLS simultanés, inondation UDP de 300 faux équipements, interface graphique pilotée de bout en bout.

## Limites connues et pistes

- Les données sont en mémoire : un redémarrage du serveur efface les incidents et les abonnements durables (une base ou un store KahaDB règlerait cela).
- L'emploi du temps est généré de façon déterministe pour la démonstration ; une vraie source (fichier, base) est la suite naturelle.
- Interopérabilité CORBA avec un autre langage non réalisée : les cinq technologies retenues couvrent déjà le besoin.
- Authentification des utilisateurs et des équipements à ajouter pour un vrai déploiement.

## Travail en solo

Ce projet a été conçu, développé, testé et documenté par une seule personne. L'historique Git retrace l'ordre de construction :
modèles et RMI/JNDI, puis JMS, puis TCP et UDP, puis interface graphique, TLS, Docker et tests.
