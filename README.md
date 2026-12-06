# Nabdh Campus (نبض) — radar de pannes réparti

> *Nabdh* signifie « pouls » : le pouls du campus. Les étudiants signalent une panne (projecteur, réseau, climatisation…),
> le système **regroupe les signalements en incidents vivants**, **estime les cours impactés** et
> **recommande une salle de remplacement** proche.

Mini-projet *Développement d'applications réparties* — LSI3, Faculté des Sciences de Sfax, 2026-2027.
**Projet réalisé en solo** (pas de binôme) par Chayma Bouassida.

## Idée en une minute

1. Plusieurs étudiants signalent le même problème dans la même salle : un seul **incident** est créé, son compteur augmente
   et sa **sévérité** monte (1-2 signalements : faible, 3-4 : moyenne, 5-9 : élevée, 10+ : critique).
2. Le serveur calcule les **cours affectés** (emploi du temps du jour) et propose jusqu'à 3 **salles de remplacement** :
   libres sur le créneau, assez grandes, équipées du matériel en panne, classées par distance.
3. Tous les clients reçoivent les événements **en direct**.

## Architecture

```mermaid
flowchart LR
    subgraph Clients
        S[Étudiant<br/>signale une panne]
        O[Opérateur / technicien]
        D[Capteurs de salle]
    end
    subgraph Serveur
        R[(Registre RMI<br/>via JNDI)]
        M[IncidentManager<br/>regroupement, sévérité, impact]
        B[Bus d'événements]
        J[[Broker JMS - ActiveMQ]]
        T[Salle opérateur TCP]
        U[Récepteur UDP heartbeats]
    end
    S -- RMI --> M
    S -. lookup JNDI .-> R
    M --> B
    B -- callbacks RMI --> S
    B -- Topic JMS --> J
    J --> S
    O -- TCP --> T --> M
    D -- UDP --> U --> M
```

| Technologie | Rôle dans Nabdh Campus | Module |
|---|---|---|
| **RMI** | Service distant `IIncidentService` : signaler, lister, prendre en charge, résoudre, analyser l'impact. **Callbacks** `IClientCallback` pour pousser les événements aux clients. | `common`, `server` ✅ |
| **JNDI** | Enregistrement (`rebind`) et recherche (`lookup`) du service via `InitialContext` + `jndi.properties`, à la place de `Naming`. | `server` ✅ |
| **JMS** | Broker ActiveMQ **embarqué**. Le serveur publie chaque événement sur un **Topic** ; les clients s'abonnent avec un abonnement **durable** et un **sélecteur** (ex. `building = 'B' AND severityLevel >= 2`). ConnectionFactory et Topic obtenus par **JNDI** (`jndi-jms.properties`). | `server`, `client-core` ✅ |
| **TCP** | Salle opérateur multi-threads : un thread par technicien, numéro d'ordre de connexion, protocole texte (`LIST`, `SHOW`, `ASSIGN`, `RESOLVE`, `WHO`, `DEVICES`, `BROADCAST`), événements poussés en direct. Un client reçoit et envoie en même temps (thread de lecture dédié). | `server`, `client-core` ✅ |
| **UDP** | Les équipements envoient un datagramme `HB\|id\|salle\|CATEGORIE\|période` à chaque période. Après **3 battements manqués**, le serveur ouvre un incident tout seul (`capteur-<id>`), une seule fois par panne ; l'équipement repasse UP dès qu'il re-émet. Les datagrammes sont validés (taille, format, salle connue, nombre d'équipements borné). | `server`, `client-core` ✅ |

### Choix de conception

- **Concurrence** : `IncidentManager` protège ses données avec un `ReentrantReadWriteLock` (lectures simultanées, une seule écriture).
  Les événements sont publiés **après** la libération du verrou, par un thread dédié : un client lent ne bloque jamais les signalements.
- **Callbacks RMI** : un thread par client dans `CallbackRegistry`, donc un client mort ne retarde pas les autres (il est retiré automatiquement).
- **JMS** : le publisher s'abonne au même bus d'événements que les callbacks RMI (pattern observateur), donc la logique métier
  ne connaît pas JMS. Messages persistants avec durée de vie d'1 h : un abonné durable hors ligne reçoit ce qu'il a manqué,
  mais les alertes périmées expirent. Les champs filtrables (`building`, `roomId`, `category`, `severityLevel`…) sont des
  **propriétés** du message, ce qui permet au broker de filtrer avec un sélecteur avant l'envoi.
- **JNDI à deux niveaux** : `jndi.properties` (fabrique RMI) pour le service d'incidents, `jndi-jms.properties` (fabrique ActiveMQ)
  pour la ConnectionFactory et le Topic.
- **Salle opérateur TCP** : les réponses (thread de session) et les événements poussés (thread du bus) écrivent sur la même
  socket ; chaque réponse est écrite **en un seul bloc sous verrou**, donc une liste n'est jamais coupée par un événement.
  Le nom d'opérateur est réservé de façon atomique (`synchronized`), les lignes sont limitées à 1024 caractères,
  les connexions inactives sont fermées après 5 min, et la salle est limitée à 50 opérateurs. La fabrique de `ServerSocket` est
  injectable, ce qui permettra de passer en SSL sans toucher au protocole.
- **UDP** : la décision « équipement muet » est prise sous le verrou de l'équipement, mais l'ouverture de l'incident se fait
  **hors verrou**. Un signalement de capteur est fusionné avec les signalements d'étudiants de la même salle et catégorie :
  panne confirmée par un capteur et par des étudiants = incident plus grave.
- **DTO immuables** : `Incident`, `Room`, etc. sont des objets immuables et `Serializable`, envoyés par copie via RMI.
- **Erreurs métier** : `NabdhException` avec un code (`ROOM_NOT_FOUND`, `DUPLICATE_REPORT`, `INVALID_STATE`…).
- **Horloge injectable** (`CampusClock`) : `-Dnabdh.demoTime="MONDAY 09:30"` permet de démontrer l'emploi du temps un dimanche soir.

## Structure

```
nabdh-campus/
├── common/       modèles (Incident, Room…), interfaces RMI, NabdhException, constantes et config JNDI du JMS
├── server/       catalogue, logique d'incidents, service RMI, JNDI, broker JMS embarqué + publisher, démos
├── client-core/  abonné JMS durable, client TCP opérateur + console, simulateur d'équipements UDP (sans interface graphique)
└── README.md
```

## Lancer le projet

Prérequis : JDK 8 ou plus, Maven 3.6+.

```bash
mvn clean install                      # compile common + server

# Terminal 1 : le serveur (heure de démo : lundi 09h30)
cd server
mvn exec:java -Dnabdh.demoTime="MONDAY 09:30"

# Terminal 2 : client console de test (JNDI + RMI + callbacks)
mvn exec:java -Dexec.mainClass=com.nabdh.server.demo.ConsoleDemoClient

# Alertes JMS en direct (un terminal par abonné, depuis le dossier client-core)
cd ../client-core
mvn exec:java -Dexec.args="studentB B"            # bâtiment B uniquement
mvn exec:java -Dexec.args="chief ALL HIGH"        # tous les bâtiments, sévérité Élevée ou plus
mvn exec:java -Dexec.args="everyone"              # tout

# Salle opérateur TCP (depuis client-core, un terminal par opérateur ; tapez HELP)
mvn exec:java -Dexec.mainClass=com.nabdh.client.operator.OperatorConsole -Dexec.args="localhost 5000 alice"

# Équipements UDP : 5 appareils, NET-B2 tombe en panne après 5 s et revient 20 s plus tard
mvn exec:java -Dexec.mainClass=com.nabdh.client.udp.FleetSimulator -Dexec.args="localhost 9876 1000 NET-B2 5 20"

# Vague de 30 étudiants (depuis le dossier server), puis regarder les alertes arriver
cd ../server
mvn exec:java -Dexec.mainClass=com.nabdh.server.demo.SimulateStudents -Dexec.args="30"
```

Test de l'abonnement durable : arrêter `studentB` (Ctrl+C), relancer `SimulateStudents`, puis relancer `studentB` avec le même identifiant :
les alertes manquées du bâtiment B sont livrées. `--forget` en dernier argument supprime l'abonnement à l'arrêt.

```bash
# Preuve de sécurité en accès concurrent

# Preuve de sécurité en accès concurrent : 200 étudiants signalent au même instant
mvn exec:java -Dexec.mainClass=com.nabdh.server.demo.ConcurrencyDemo -Dexec.args="200"
```

Clients sur d'autres machines : démarrer le serveur avec `-Djava.rmi.server.hostname=<IP du serveur>` et mettre
`java.naming.provider.url=rmi://<IP du serveur>:1099` dans le `jndi.properties` du client.

Si les accents s'affichent mal dans la console : `-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8`.

## Résultats de test

- `ConcurrencyDemo 200` : **1 seul incident, 200 signalements fusionnés**, 1 événement CREATED, aucune perte de mise à jour.
- JMS, 3 abonnés en direct puis 50 signalements : `everyone` reçoit **tout**, `studentB` (`building = 'B'`) **uniquement** le bâtiment B,
  `chief` (`severityLevel >= 2`) **uniquement** les incidents Élevée/Critique (rien tant qu'aucun incident n'atteint ce niveau).
- Abonnement durable : `studentB` arrêté pendant 30 signalements, puis relancé avec le même identifiant : **12 alertes** livrées,
  toutes du bâtiment B, aucune fuite des autres bâtiments.
- UDP : `NET-B2` muet pendant 12 s → **1 seul incident** ouvert ~3 s après l'arrêt (`capteur-NET-B2`), état DOWN visible via `DEVICES`,
  puis UP au retour des battements. Datagrammes invalides (vide, binaire, 2 000 octets, salle inconnue, période hors bornes…) ignorés ;
  inondation de 300 faux équipements plafonnée à 200 sans planter le serveur.
- TCP : 40 opérateurs simultanés → 160 réponses `OK` sur 160 attendues, 0 erreur. Commandes avant `HELLO`, nom déjà pris,
  identifiant invalide, ligne de 2 000 caractères : tous refusés proprement (`ERR CODE message`).
- `ConsoleDemoClient` : lookup JNDI, 5 signalements fusionnés, doublon refusé, 2 cours impactés avec salles de remplacement,
  prise en charge puis résolution, tous les callbacks reçus dans l'ordre.

## Captures d'écran

_À compléter : démarrage du serveur, ConsoleDemoClient, ConcurrencyDemo._

## État d'avancement

- [x] Module `common` : modèles et interfaces distantes
- [x] Module `server` : RMI + JNDI + logique d'incidents + concurrence
- [x] JMS : broker embarqué, Topic, abonnés durables, sélecteurs
- [x] Salle opérateur TCP et heartbeats UDP
- [ ] Interface graphique Swing
- [ ] SSL, Docker
