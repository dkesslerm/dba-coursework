# P3 - Grid rescue

DBA practice 3, group 302 (UGR 2026/27).

Four JADE agents rescue 8 reindeer on a grid and bring them back to Santa's cabin. The map and the mission state live on the DBA Lab server; the agents only talk to each other with FIPA messages. The mission succeeds when the run ends with `RESCUE_DELIVERED` and Santa answers `HoHoHo!`.

## How to run it

Put `jade.jar` and `gson-2.11.0.jar` in `lib/`, and create a `.env` file (copy `.env.example`):

```
DBA_LAB_URL=http://orca.ugr.es:8080
DBA_TOKEN=<your token>
DBA_CHALLENGE_ID=20
```

20 is M1, 21 is M2, 22 is M3. You need the UGR network or VPN.

Clean and Build in NetBeans, then from `p3_project` (PowerShell):

```powershell
java -cp "lib\jade.jar;lib\gson-2.11.0.jar;dist\p3_project.jar" jade.Boot -local-host localhost -port 1200 -agents "elf:agents.elf.ElfAgent;santa:agents.santa.SantaAgent;rudolph:agents.rudolph.RudolphAgent;searcher:agents.searchagent.SearchAgent"
```

On Linux or macOS, use `/` in the paths and `:` between the jars:

```bash
java -cp "lib/jade.jar:lib/gson-2.11.0.jar:dist/p3_project.jar" jade.Boot -local-host localhost -port 1200 -agents "elf:agents.elf.ElfAgent;santa:agents.santa.SantaAgent;rudolph:agents.rudolph.RudolphAgent;searcher:agents.searchagent.SearchAgent"
```

Santa's validation is random: if it's rejected (`REJECT_PROPOSAL`), just run it again. If Santa answers `Error ...` instead, DBA Lab could not be used: check the VPN first.

## Agents

- **Santa** creates the run, accepts or rejects the volunteer, and checks the delivery.
- **Searcher** volunteers, then walks to each reindeer and to the cabin.
- **Rudolph** gives the destinations one by one and confirms each reindeer.
- **Elf** translates between the searcher and Santa. It never connects to DBA Lab.

Each agent has a **Behaviour** (the steps and the messages) and, except the elf, an **Environment** (its calls to DBA Lab). Arrows to DBA Lab are actions, dotted ones are sensor reads; arrows between agents are JADE messages.

```mermaid
flowchart LR
    subgraph SE["Searcher"]
        SB["<b>SearchAgentBehaviour</b><br/>step 0: volunteer()<br/>step 1: waitForSanta()<br/>step 2: waitForDestination()<br/>step 3: navigate() → arrive()<br/>step 4: waitForDelivery()<br/>reportDelivery() · askElf() · fail()"]
        SEnv["<b>SearchAgentEnvironment</b><br/>join() · sync()<br/>readBumpers() · move()<br/>known map"]
        SP["<b>GridPolicy</b><br/>decide() → A*"]
        SB --> SEnv
        SB --> SP
    end

    subgraph EL["Elf"]
        EB["<b>ElfBehaviour</b><br/>action(): receive → translate() → reply"]
    end

    subgraph SA["Santa"]
        CB["<b>SantaBehaviour</b><br/>step 0: waitForVolunteer()<br/>step 1: waitForDelivery()"]
        CEnv["<b>SantaEnvironment</b><br/>start() · validate()<br/>deliver() · close()"]
        CB --> CEnv
    end

    subgraph RU["Rudolph"]
        RB["<b>RudolphBehaviour</b><br/>step 0: waitForRunId()<br/>step 1: waitForArrival()<br/>sendObjective() · sendFailure()"]
        REnv["<b>RudolphEnvironment</b><br/>join() · first()<br/>confirm(id) · readObjective()"]
        RB --> REnv
    end

    L[("<b>DBA Lab</b><br/>one shared run")]

    SB <-->|"REQUEST / INFORM<br/>translations"| EB
    SB <-->|"PROPOSE / ACCEPT · REJECT<br/>REQUEST / INFORM HoHoHo!<br/>CANCEL"| CB
    SB <-->|"REQUEST runId, arrived id=k<br/>INFORM next objective"| RB

    CEnv -->|"POST /runs<br/>grid.rescue.validate<br/>grid.rescue.deliver"| L
    REnv -->|"grid.rescue.next-objective<br/>FIRST / CONFIRM"| L
    REnv -.->|"grid.rescue.objective"| L
    SEnv -->|"grid.move.north/east/south/west"| L
    SEnv -.->|"grid.position · grid.bumpers<br/>grid.energy"| L
```

| Agent | Steps (Behaviour) | DBA Lab actions | Sensors |
|---|---|---|---|
| Searcher | 0: volunteer · 1: wait for Santa, join, send the runId · 2: wait for a destination · 3: one move per cycle, then arrive (back to 2, or 4 after the cabin) · 4: wait for the delivery result | `grid.move.north/east/south/west` | `grid.position`, `grid.bumpers`, `grid.energy` |
| Elf | translates every request (never ends) | - | - |
| Santa | 0: create the run and validate · 1: check the delivery, or stop on CANCEL | create the run, `grid.rescue.validate`, `grid.rescue.deliver` | - |
| Rudolph | 0: join + FIRST · 1: CONFIRM each reindeer, send the next objective | `grid.rescue.next-objective` (FIRST or CONFIRM) | `grid.rescue.objective` |

## Protocol

```mermaid
sequenceDiagram
    participant S as Searcher
    participant E as Elf
    participant C as Santa
    participant R as Rudolph
    participant L as DBA Lab

    S->>E: REQUEST "Bro I volunteer. En Plan"
    E-->>S: INFORM (Santa's language)
    S->>C: PROPOSE
    C->>L: create run + validate
    C-->>S: ACCEPT_PROPOSAL "... runId=N ..."
    S->>E: REQUEST (translate the answer)
    E-->>S: INFORM
    S->>R: REQUEST "runId=N"
    R->>L: FIRST + read objective
    R-->>S: INFORM "REINDEER id=1 x=.. y=.."
    loop 8 reindeer
        S->>L: moves until on the reindeer
        S->>R: REQUEST "arrived id=k"
        R->>L: CONFIRM k + read objective
        R-->>S: INFORM next reindeer, or the cabin
    end
    S->>L: moves until on the cabin
    S->>E: REQUEST "Bro I am at the cabin with all the reindeer. En Plan"
    E-->>S: INFORM
    S->>C: REQUEST
    C->>L: deliver
    C-->>S: INFORM "HoHoHo!"
```

The searcher only joins the run once Santa has accepted it, because anything done before the validation makes the run fail.

- **Conversations:** `rescue-mission` (searcher ↔ Santa), `reindeer` (searcher ↔ Rudolph), and a new `translation-N` for each translation. We always answer with `createReply()` and wait with `blockingReceive` + `MessageTemplate`.
- **Performatives:** PROPOSE / ACCEPT_PROPOSAL / REJECT_PROPOSAL with Santa (the searcher offers itself, Santa decides), REQUEST / INFORM for the rest, FAILURE when Santa or Rudolph has an error or an action fails, CANCEL when the searcher has to stop after being accepted, NOT_UNDERSTOOD for a wrong performative or language.
- **When something fails:** if the searcher has to stop after Santa accepted it (Rudolph sent a FAILURE, the network keeps failing, the run ended), it sends CANCEL to Santa. Santa then stops and closes the run if it's still active, so we don't have to wait for it to expire.
- **Languages:** the searcher speaks `Bro ... En Plan`, Santa reads `Rakas Joulupukki ... Kiitos` and writes `Hyvää joulua ... Nähdään pian`. The elf only swaps these expressions. Rudolph and `HoHoHo!` need no translation.

## Code

```
src/
├── common/       DBAClient: HTTP calls to DBA Lab
├── policy/       A* from P2 (Position, Node, GridPolicy)
├── agents/       elf, santa, rudolph, searchagent
└── gui/          debug window
```

Same structure as P2: the **Environment** talks to DBA Lab, the **Agent** creates the environment and the behaviour, and the **Behaviour** holds the protocol and the decisions (a small state machine on `step`).

- **common/** `DBAClient` is the only class that sends HTTP requests: `findAgentTypeId`, `startRun`, `closeRun`, `readSensor`, `sendAction`. Each environment has its own client. If the answer to an action is lost, it checks `/actions/last` instead of sending it again.
- **policy/** `GridPolicy.decide(position, target, knownMap)` runs A* and returns the first move (`grid.move.*`). `Position` is a cell (x, y) and `Node` an A* node (g, h, parent).
- **gui/** `MissionView` is the window shared by the 4 agents: `send()` sends a message and draws it, `action/sensor/answer/moving` draw the DBA Lab calls. `GridView` draws the grid, `SequenceView` the sequence diagram.

## Navigation

At each step the searcher reads its bumpers, runs A* on the map it knows, and makes the first move of the path. Unknown cells count as free, and the walls it finds are kept for the whole run.

To save requests, the position and the energy are read once and then updated locally after each move. They're read again after a rejected or lost move, and before telling Rudolph we've arrived.

If the answer to an action is lost, we never send it again blindly: `DBAClient` asks DBA Lab for the last recorded action (`/actions/last`) to know whether it was applied.

## Debug window

A window opens with the agents (closing it doesn't stop JADE):
- **left:** the grid as the searcher sees it (walls, walked cells, planned path, reindeer, target)
- **right:** a live sequence diagram of the messages and DBA Lab calls, coloured by performative and type