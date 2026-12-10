# DBA Lab guide for Lab 3 · Grid rescue

Agent-Based Development · University of Granada · Academic year 2026/2027

This guide builds on the [DBA Lab connection guide](pr2/guia-api-dba-lab-en.md) from Lab 2. Reuse your UGR network or VPN setup, your personal token and the HTTP client you developed. All paths in this guide start with `/api/v1`. Include `Authorization: Bearer <token>` in every request and `Content-Type: application/json` whenever the request has a JSON body.

## Discovering the challenge and its participants

1. Call `GET /api/v1/challenges` to list the available challenges and their identifiers. Call `GET /api/v1/challenges/{challengeId}` to retrieve the rescue challenge details. For this challenge, `environmentType` is `GRID_2D` and `missionType` is `RESCUE`.
2. Each entry in `agents` includes `roleCode`, `agentTypeId`, `agentTypeCode`, `isDefault`, `actionCodes` and `sensorCodes`. Select the entry by `roleCode` and use its `agentTypeId` in the paths. The DBA Lab roles are `SANTA`, `PRINCIPAL` (the search agent) and `RUDOLPH`. The elf translator communicates only through JADE and needs no connection to the lab.
3. Santa starts the run once by calling `POST /api/v1/runs` with the body `{"challengeId": 123}`. Replace `123` with the challenge identifier. The `201` response includes `control.runId`. This operation registers all three participants and leaves the run active, awaiting candidate validation.

The `runId` identifies a specific attempt. The token authenticates the student who owns the run. Configure all three local agents that interact with DBA Lab to use the same personal token. Each team member uses their own token for their own runs. To act as a particular participant, use the shared `runId` and the role’s `agentTypeId`. Each student can have only one active run at a time.

```sh
curl -i -H "Authorization: Bearer $DBA_TOKEN" \
  "$DBA_LAB_URL/api/v1/challenges/$DBA_CHALLENGE_ID"
```

## Operations by participant

Use the prefix `/api/v1/runs/{runId}/agents/{agentTypeId}` for actions, perceptions and result queries for Santa, the search agent and Rudolph. You can build these paths with a single function that takes the `runId` and the relevant role’s `agentTypeId`.

| Method and suffix | Purpose |
| --- | --- |
| `POST /actions` | Perform an action. The body includes `actionCode` and, where applicable, `request`. |
| `POST /perceptions/{sensorId}` | Read a sensor. Send no request body. Returns `sensorId`, `value` and `control`. |
| `GET /actions/{actionId}` | Retrieve an action result recorded for this participant. |
| `GET /actions/last` | Retrieve this participant’s most recent action record. |

| Role | Operation | JSON body or sensor reading |
| --- | --- | --- |
| `SANTA` | Validate the candidate | `{"actionCode":"grid.rescue.validate"}` |
| `SANTA` | Verify delivery | `{"actionCode":"grid.rescue.deliver"}` |
| `RUDOLPH` | Activate the first destination | `{"actionCode":"grid.rescue.next-objective","request":{"kind":"FIRST"}}` |
| `RUDOLPH` | Confirm a pickup and advance | `{"actionCode":"grid.rescue.next-objective","request":{"kind":"CONFIRM","objectiveId":1}}`. Replace `1` with the `id` returned by the sensor for the reindeer awaiting pickup. |
| `RUDOLPH` | Read the current objective | Sensor `grid.rescue.objective`. Before the first destination is activated, `value` contains `{"kind":"NONE"}`. It then contains an object with `kind` (`REINDEER` or `CABIN`), `id`, `x` and `y`. |
| `PRINCIPAL` | Move one cell | Set the direction to `grid.move.north`, `grid.move.east`, `grid.move.south` or `grid.move.west` in `actionCode`. For example, `{"actionCode":"grid.move.east"}`. |
| `PRINCIPAL` | Check position | Sensor `grid.position`. Returns `x` and `y`, the column from the left and the row from the top, respectively. Both start at zero. |
| `PRINCIPAL` | Check adjacent cells | Sensor `grid.bumpers`. Returns `north`, `east`, `south` and `west`. Each is `true` if an obstacle or map boundary blocks the corresponding cell. |
| `PRINCIPAL` | Check energy if listed in `sensorCodes` | Sensor `grid.energy`. Returns `mode: "FINITE"` and `remaining`, or `mode: "UNLIMITED"`. |

The search agent receives its destinations through JADE. The `grid.target` sensor from Lab 2 is unavailable in rescue missions. Rudolph’s sensor reveals only the active objective. Repeated readings return the same objective until an action advances the mission.

The following example shows how Rudolph reads the objective in an active run after successful validation. Obtain `DBA_RUDOLPH_TYPE_ID` from the challenge details.

```sh
curl -i -X POST -H "Authorization: Bearer $DBA_TOKEN" \
  "$DBA_LAB_URL/api/v1/runs/$DBA_RUN_ID/agents/$DBA_RUDOLPH_TYPE_ID/perceptions/grid.rescue.objective"
```

> **Lab 2 compatibility.** For action and perception `POST` requests, omitting `/agents/{agentTypeId}` selects the search agent (`PRINCIPAL`) by default.

## Mission rules and official outcome

- **Validation.** Before validation, you can check the run status or abandon the run. Santa’s validation is the only permitted operation in the world. Requesting a recognised Grid sensor reading before validation closes the run and returns `409 RUN_NOT_ACTIVE` without a reading. Check the run status to see `RESCUE_VALIDATION_REQUIRED`. Any other valid Grid action before validation causes the same failure. An applied validation action with `control.runStatus: "ACTIVE"` indicates acceptance. Rejection results in `FAILED` with `RESCUE_CANDIDATE_REJECTED`.
- **Pickup.** `FIRST` activates the first destination. `CONFIRM` requires the identifier of the reindeer awaiting pickup and the search agent must be at that reindeer’s official position. The same action confirms the pickup and activates the next destination. After the last reindeer, it activates `CABIN`. An incorrect position results in `RESCUE_WRONG_POSITION`. Performing a mission operation out of sequence, such as validating again or advancing after the cabin has been activated, closes the run with `RESCUE_OUT_OF_SEQUENCE`.
- **Delivery.** The run remains active when the search agent reaches the cabin as long as all other conditions allow it. Santa’s action checks that all reindeer have been collected and that the search agent is at the cabin. If the check fails, the lab closes the run. If both conditions are met, it records `SUCCEEDED` with reason code `RESCUE_DELIVERED`. When energy is limited, using the last unit to enter the cabin ends the run due to energy depletion before delivery can be verified. Each move in a cardinal direction costs one unit of energy in this mode. The three mission actions and sensor readings consume no energy.

An HTTP `200` response may report an action as `APPLIED` or `REJECTED`. Even an `APPLIED` action can cause the mission to fail. Check `control.runStatus` and `control.reasonCode`. You can continue if the status is `ACTIVE`. The states `SUCCEEDED`, `FAILED`, `EXPIRED` and `INTERRUPTED` close the run for all participants. The field `control.remainingObjectives` refers to the mission as a whole. It does not count the remaining reindeer.

## Uncertain outcomes and closing a run

`GET /api/v1/runs/{runId}` returns the current run status and remains available after the run ends. To abandon an active run, call `POST /api/v1/runs/{runId}/close` without a body. The default timeout is five minutes from the start of the run or the last applied action by any participant. JADE messages, sensor readings and rejected actions do not reset the timer.

HTTP errors include `code` and `message`. The error `400 MALFORMED_REQUEST` indicates an invalid request, `404 PARTICIPANT_NOT_FOUND` a participant selector that does not match the run, `409 RUN_BUSY` an operation in progress or pending, and `422 SENSOR_NOT_AVAILABLE` a sensor the participant cannot access. The error `503 RESULT_UNCONFIRMED` means the action may have been recorded without a confirmed final result.

If you lose the response to an action, retrieve the participant’s record using `GET /actions/{actionId}` if you know the ID, or `GET /actions/last` for the same participant. The response includes `actionId`, `actionStatus`, `reasonCode`, `control` and `input`. When using `/last`, check that `input` matches the request and that `actionId` is greater than the last confirmed ID for that role. Keep at most one unresolved action per participant. If its status is still `STARTED`, keep querying it by ID until it finishes. IDs are assigned across the entire run, so there may be gaps between consecutive IDs for one role. This lets you recover the recorded result without repeating the random draw, pickup or move.
