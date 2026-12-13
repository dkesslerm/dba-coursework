# P3 - Grid rescue

DBA practice 3, group 302 (UGR 2026/27).

Four JADE agents have to rescue 8 reindeer on a grid and bring them back to Santa's cabin. The map and the state of the mission are on the DBA Lab server, the agents only talk to each other with FIPA messages.

The mission is a success when the run ends with `SUCCEEDED` / `RESCUE_DELIVERED` and Santa answers `HoHoHo!`.

M1 (100x100) is done: run 4842, 375 moves, 45 energy left.

## How to run it

You need `jade.jar` and `gson-2.11.0.jar` in `lib/`, and a `.env` file (copy `.env.example`):

```
DBA_LAB_URL=http://orca.ugr.es:8080
DBA_TOKEN=<your token>
DBA_CHALLENGE_ID=20
```

20 is M1, 21 is M2 and 22 is M3. You also have to be on the UGR network or VPN.

Clean and Build in NetBeans, then from the `p3_project` folder (PowerShell):

```powershell
java -cp "lib\jade.jar;lib\gson-2.11.0.jar;dist\p3_project.jar" jade.Boot -local-host localhost -port 1200 -agents "elf:agents.Elf.ElfAgent;santa:agents.Santa.SantaAgent;rudolph:agents.Rudolph.RudolphAgent;searcher:agents.SearchAgent.SearchAgent"
```

Don't change the agent names, the code uses them to send the messages. Santa's validation is random, so if it gets rejected just launch it again.

## Agents

- **Santa** creates the run, accepts or rejects the volunteer, and checks the delivery at the end.
- **Searcher** volunteers and then moves on the grid to each reindeer and to the cabin.
- **Rudolph** gives the destinations one by one and confirms each reindeer.
- **Elf** translates between the searcher and Santa. It's the only one that doesn't connect to DBA Lab.

Santa, Rudolph and the searcher use the same run, each with its own role (`SANTA`, `RUDOLPH`, `PRINCIPAL`). We look up the `agentTypeId` of each role in the challenge instead of hardcoding it, because it changes between maps.

## Sequence

```mermaid
sequenceDiagram
    participant S as Searcher
    participant E as Elf
    participant C as Santa
    participant R as Rudolph
    participant L as DBA Lab

    S->>E: REQUEST "Bro I volunteer. En Plan"
    E-->>S: INFORM "Rakas Joulupukki I volunteer. Kiitos"
    S->>C: PROPOSE (translated text)
    C->>L: create run + validate
    C-->>S: ACCEPT_PROPOSAL "Hyvää joulua Accepted runId=N. Nähdään pian"
    S->>E: REQUEST (translate the answer)
    E-->>S: INFORM "Bro Accepted runId=N. En Plan"
    S->>R: REQUEST "runId=N"
    R->>L: FIRST + read objective
    R-->>S: INFORM "REINDEER id=1 x=.. y=.."
    loop 8 reindeer
        S->>L: sensors + moves until on the reindeer
        S->>R: REQUEST "arrived id=k"
        R->>L: CONFIRM k + read objective
        R-->>S: INFORM next reindeer (or "CABIN id=0 x=.. y=..")
    end
    S->>L: sensors + moves until on the cabin
    S->>E: REQUEST "Bro I am at the cabin with all the reindeer. En Plan"
    E-->>S: INFORM (Santa's language)
    S->>C: REQUEST (reply to the ACCEPT_PROPOSAL)
    C->>L: deliver
    C-->>S: INFORM "HoHoHo!"
```

In words: the searcher asks the elf to translate its offer and sends the PROPOSE to Santa itself. Santa creates the run and validates it. If it's rejected he answers REJECT_PROPOSAL and that's the end. If it's accepted, the searcher gets the answer translated, takes the runId and only then joins the run (reading a sensor before the validation kills the run). Then it sends the runId to Rudolph, who activates the first objective and sends its position.

The searcher walks to the reindeer and tells Rudolph when it's on it. Rudolph confirms it and sends the next one. After the 8th reindeer he sends the cabin and stops. At the cabin the searcher reports to Santa (through the elf), Santa calls deliver and answers HoHoHo!.

## Messages

There are three kinds of conversations:
- `rescue-mission` between the searcher and Santa (the offer and the delivery)
- `reindeer` between the searcher and Rudolph
- `translation-1`, `translation-2`... with the elf, a new one for each translation

We always answer with `createReply()` so each conversation stays in the same thread, and we use `blockingReceive` with a `MessageTemplate` to only take the message we're waiting for.

Performatives:
- PROPOSE / ACCEPT_PROPOSAL / REJECT_PROPOSAL with Santa, because the searcher offers itself and Santa decides.
- REQUEST / INFORM for everything else (translations, destinations, delivery).
- FAILURE when a confirm or the delivery goes wrong.
- NOT_UNDERSTOOD when the performative or the language is wrong. The agent then stays on the same step.

Languages:
- searcher: `Bro <body> En Plan`
- to Santa: `Rakas Joulupukki <body> Kiitos`
- from Santa: `Hyvää joulua <body> Nähdään pian`

The elf only changes the expressions, never the body. Messages with Rudolph aren't translated, and `HoHoHo!` doesn't need the elf.

## DBA Lab

| Role | Actions | Sensors |
|---|---|---|
| SANTA | `grid.rescue.validate`, `grid.rescue.deliver` | - |
| RUDOLPH | `grid.rescue.next-objective` with `{"kind":"FIRST"}` or `{"kind":"CONFIRM","objectiveId":N}` | `grid.rescue.objective` |
| PRINCIPAL | `grid.move.north/east/south/west` | `grid.position`, `grid.bumpers`, `grid.energy` |

`x` is the column and `y` the row from the top, so north is y - 1. The cabin is id 0.

Each action answer has an `actionStatus` (was my action applied or rejected) and a `control.runStatus` (is the mission still running). They're not the same thing: an applied action can still end the run, for example with the last unit of energy. That's why we always check `runStatus`.

The run can be `ACTIVE`, `SUCCEEDED`, `FAILED`, `EXPIRED` or `INTERRUPTED`. Anything other than ACTIVE closes it for all the agents. The `reasonCode` tells why:
- `RESCUE_DELIVERED`: success
- `RESCUE_CANDIDATE_REJECTED`: Santa's validation said no
- `RESCUE_WRONG_POSITION`: confirm while the searcher wasn't on the reindeer
- `RESCUE_OUT_OF_SEQUENCE`: something done in the wrong order
- `RUN_NOT_ACTIVE` (409): action on a closed run, or before the validation

Things that make the run fail: doing anything before Santa validates, entering the cabin with the last energy unit, and 5 minutes without any applied action (messages and sensor reads don't count). You can only have one active run at a time.

## Code

```
src/
├── common/DBAClient    calls to DBA Lab (HTTP + JSON)
├── policy/             A* from P2 (Position, Node, GridPolicy)
└── agents/
    ├── Elf/            ElfAgent, ElfBehaviour
    ├── Santa/          SantaAgent, SantaBehaviour, SantaEnvironment
    ├── Rudolph/        RudolphAgent, RudolphBehaviour, RudolphEnvironment, Objective
    └── SearchAgent/    SearchAgent, SearchAgentBehaviour, SearchAgentEnvironment
```

We kept the same structure as P2. The Environment talks to DBA Lab and keeps the result of the last action, the Agent just creates the environment and the behaviour in `setup()`, and the Behaviour has the protocol and the decisions (a small state machine with `step`). The elf has no environment since it never connects to DBA Lab.

## Navigation

The searcher does one move per `action()`: it reads the position, the bumpers and the energy, checks if it's on the target, otherwise runs A* and sends the move.

The walls found by the bumpers are saved in a map for the whole run, so what we saw on the way to a reindeer is reused for the next ones. Unknown cells count as free. A* (Manhattan distance) is recomputed at every step and we only take the first move, so the path changes when a new wall appears.

## What's missing

- M2 and M3 not tested yet. A* from scratch at every step and 4 HTTP calls per move will probably be too slow on big maps.
- Energy is read but not used to decide anything.
- Lost answers (network error or 503) are only handled while the searcher moves: it reads its position again and goes on (3 tries max). Not for Rudolph's and Santa's actions.
- If one agent stops, the others keep waiting until the run expires.
