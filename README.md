# SeaPort

**A Java simulation of ships, berths and the people who keep a harbor moving.**

I originally built SeaPort as an undergraduate project for **CMSC 335, Object-Oriented and Concurrent Programming**. The first version used Java Swing and a thread for each job. I expanded it to make the scheduling decisions visible. You can now watch ships move through the harbor, see which workers each job needs, and experiment with what happens when two vessels compete for the same crew.

![SeaPort running the Baltimore scenario with four occupied berths, three ships waiting, job progress and crew availability](docs/overview.png)

[Run the demo](#run-the-demo) · [Try a scenario](#try-a-scenario) · [Create a world](#create-a-world) · [Understand the scheduler](#how-the-scheduler-works) · [Run tests](#testing)

## Run the demo

Use a **JDK 21 or newer** and a current browser with JavaScript enabled. The Java launcher compiles the project from source. The JDK provides the compiler and web server, and the repository includes the UI and example data.

From a terminal on Windows, macOS or Linux, run

```sh
git clone https://github.com/davenull311/SeaPort.git
cd SeaPort
java Build.java
```

Open **[http://127.0.0.1:8080/](http://127.0.0.1:8080/)** on the same computer. Keep the terminal open. Press **Ctrl+C** there to stop the server.

- If you downloaded a ZIP, extract it and run `java Build.java` in the folder containing this README.
- If port 8080 is busy, use `java Build.java 0` and open the address printed by the launcher. You can also choose a port with `java Build.java 9090`.
- If the compiler is missing, check `java -version` and `javac -version`. Both should point to a full JDK 21 or newer.
- Use the printed address exactly. The server checks the loopback host and serves the page, scripts and simulation together. Opening the HTML file directly will not start the simulation.

The example starts when the browser first requests simulation state. It uses fictional vessels, workers and timings. The berth diagram is schematic and the port names are illustrative.

## Try a scenario

**Why is Kestrel waiting when an operator is free?** Start in Baltimore and select **Load containers** in the Jobs table. Kestrel needs two operators. Meridian has already reserved two of the three for **Unload cargo**. Kestrel waits without claiming the remaining worker.

1. Select **Pause** in the toolbar to freeze the clock. Open **Unload cargo** to see its assigned workers.
2. Close the details and cancel **Unload cargo** with the × in its row. Kestrel can now start. Meridian stays alongside until **Refuel** also ends.
3. Resume the clock and select **5×**. Watch Atlas take the first available berth. Open **Activity** to see the departure and arrival in order.
4. Select the port name and switch to **Annapolis**. Filter jobs to **Blocked**, then open **Paint hull**. There is no painter at this port. The job records the reason and releases the vessel to finish its other work.
5. Use the circular arrow to restart. In an uninterrupted run, Atlas takes Meridian’s berth at exactly **90 simulated seconds**.

<details>
<summary>See the narrow-screen layout</summary>

<img src="docs/mobile.png" alt="SeaPort at 390 pixels wide with simulation controls and a two-column berth diagram" width="390">

</details>

### Controls

| Control | What it changes |
| --- | --- |
| Port name | Selects a port for this tab. All ports continue to share the simulation clock. |
| Pause, Resume, 1× to 10× | Controls time for the whole world. Commands still take effect while the clock is paused. |
| Berth, queued ship or job name | Shows live details, including dimensions, cargo or passenger data, assigned workers and reasons for waiting. |
| Job pause or resume | Freezes one running job and retains its workers until it resumes or is cancelled. |
| Job × | Cancels a running, paused or waiting job immediately. Progress stays at the point of cancellation. |
| Directory | Searches names, IDs and skills across one or all ports. Filter by record type. Sort ships or the queue by name, ID, weight, length, width or draft without changing arrival order. |
| Activity | Shows events for the selected port, newest first, from the last 300 events across the world. |
| Restart | Restores the last successfully loaded file and resets the clock and speed. |
| Load world | Imports a local text file or restores the bundled example. A rejected file leaves the current run intact. |

**One process hosts one world.** All tabs connected to that process share controls, imports and resets. Changes last until the server stops. To compare two independent scenarios, start another process on a different port.

## Create a world

Start with [the two-port example](cmsc335.project4/src/web/sample.txt) or save this small scenario as `harbor.txt` and choose **Load world → Load file**.

```text
// One berth, two vessels, one mechanic
port Harbor 1 0
dock East 2 1
cship Atlas 3 2 24000 170 25 9 11000 13000 350000
pship Aurora 4 1 18000 152 23 7 850 480 410
person Jo 5 1 mechanic
job Inspect_engine 6 3 12.5 mechanic
job Service_engine 7 4 8 mechanic
```

Atlas starts at East. Aurora is attached to the port, so it waits in the queue. At 12.5 seconds Atlas departs and Jo moves to Aurora. The run ends at 20.5 seconds.

### File reference

Each record starts with `type name id parent`. Separate fields with whitespace. Use UTF-8 text up to 256 KiB. Blank lines and comments beginning with `//` or `#` are ignored, including trailing comments.

| Type | Parent ID | Remaining fields, in order |
| --- | --- | --- |
| `port` | `0` | None |
| `dock` | Port | None |
| `cship` | Dock or port | Weight, length, width, draft, cargo weight, cargo volume, cargo value |
| `pship` | Dock or port | Weight, length, width, draft, passengers, rooms, occupied rooms |
| `person` | Port | One skill |
| `job` | Ship or initially occupied dock | Duration in seconds, then zero or more skills |

- IDs are unique positive 32-bit integers. Records may refer to parents later in the file. Include at least one port. Each dock can have at most one initial occupant.
- Names are single tokens. Use underscores for spaces in the UI. IDs distinguish identical names.
- Skill matching is case-sensitive. Repeat a skill to request multiple people, as in `job Lift 42 3 15 operator operator`. A job with no skills only needs a berth.
- Use finite nonnegative numbers and decimal points. Passenger and room counts are integers. Durations round to milliseconds, with a minimum of one millisecond after rounding and a maximum of 1,000 days.
- The UI displays length, width and draft in metres. Choose consistent units for other measurements. The scheduler does not simulate tides, capacity limits, travel time or physical fit.

## How the scheduler works

The original model still centers on `Thing`, `SeaPort`, `Dock`, `Ship`, `Person` and `Job`. The important change is how simulated concurrency is implemented. Jobs can overlap while the Java server serializes changes to shared state. This makes the same scenario reproducible in tests without waiting for real time to pass.

1. **Parse and link.** `World` indexes records, checks parent types and attaches jobs. Only a valid candidate replaces the running world.
2. **Check feasibility.** Each port checks the total number of people with each required skill. Impossible jobs become **Blocked**. A temporary shortage leaves a job **Waiting**.
3. **Dispatch.** Each free berth takes the next ship with unfinished work in file order. Docks and their jobs are considered in input order. A job reserves its entire crew together. Another feasible job can run while it waits.
4. **Advance.** The server samples a monotonic clock on each request for state or a command. `Simulation` advances every running job to the next completion boundary, releases simultaneous finishers together, then applies any remaining time to the next jobs. A slow or background tab catches up on its next request.
5. **Depart.** A vessel leaves when all jobs are completed, cancelled or blocked. Both sides of the dock assignment are cleared. Jobless ships never occupy a working berth. The Directory retains the manifest after departure.

If every runnable job is individually paused, the clock shows **Idle** until one resumes or is cancelled. **Complete** means every job has reached a terminal state. Check the status filters to distinguish successful, cancelled and blocked work.

### Source guide

| Location | Responsibility |
| --- | --- |
| [Build.java](Build.java) | Compiles into a fresh temporary directory, runs the app or tests and cleans up on exit. |
| [Java model](cmsc335.project4/src/cmsc335/project4/) | Original package, ship subclasses, record fields and port relationships. |
| [World.java](cmsc335.project4/src/cmsc335/project4/World.java) | UTF-8 world format, field validation, line numbers and reference resolution. |
| [SeaPort.java](cmsc335.project4/src/cmsc335/project4/SeaPort.java) and [ResourcePool.java](cmsc335.project4/src/cmsc335/project4/ResourcePool.java) | Berth handoff, skill counts and all-or-nothing worker reservations. |
| [Simulation.java](cmsc335.project4/src/cmsc335/project4/Simulation.java) and [Job.java](cmsc335.project4/src/cmsc335/project4/Job.java) | Event timing, state transitions, job controls and activity history. |
| [SeaPortProgram.java](cmsc335.project4/src/cmsc335/project4/SeaPortProgram.java) and [Snapshot.java](cmsc335.project4/src/cmsc335/project4/Snapshot.java) | Local HTTP server, command handling and JSON views of the model. |
| [Browser UI](cmsc335.project4/src/web/) | HTML, CSS and JavaScript. The berth and ship illustrations are generated as SVG from live occupancy. |

### Local use and limitations

This is an educational simulator designed for small scenarios on one computer. The server binds to `127.0.0.1`, serves a fixed list of assets and checks the browser origin and world revision on writes. Imported data stays in process memory. There are no user accounts, persistent storage or remote access controls. Keep it on loopback and use fictional or non-sensitive files.

## Testing

From the repository root run

```sh
java Build.java test
```

The [regression suite](cmsc335.project4/test/cmsc335/project4/SimulationTest.java) compiles with lint warnings treated as errors. It exercises parsing, malformed input, duplicate IDs, repeated skills, concurrent completions, cancellation, fractional durations, port isolation, queue order, failed imports and the sample run. HTTP tests use a temporary loopback port. No external testing framework is required.

For a quick browser check, run the scenario above, search for `welder` in **Directory → Crew**, then try importing a file with an unknown parent. Verify that the line number appears and the previous world remains available.
