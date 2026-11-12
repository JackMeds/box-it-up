# FreezeFactory

FreezeFactory is a **performance mod** for Minecraft 26.3 (NeoForge). You draw a box around a factory that has reached
steady state. The mod measures what goes in and what comes out, then stops every machine inside the box and runs the
whole line as one black box that turns the measured inputs into the measured outputs. In the long run the throughput
matches vanilla, but the block entities inside the box no longer tick.

- It only optimises performance. It adds no new resources, recipes, or gameplay.
- It costs nothing to keep a box sealed: no FE and no other upkeep.
- It adds exactly three blocks and their block items. There are no other items.

## The three blocks

| Block | Role |
|---|---|
| `freezefactory:controller` | Starts, cancels and unseals the box. It drives the state machine. |
| `freezefactory:input_port` | Proxy input. Feed it from outside, the same way you fed the factory before. |
| `freezefactory:output_port` | Proxy output. Pull the products from its outer faces. |

### Building a box

1. Place one `input_port`, one `output_port` and the `controller` so that the **smallest box containing all three**
   covers the factory. The box is that axis-aligned bounding box.
   - All three blocks must lie on the box's **surface**, meaning at least one coordinate equals the box's minimum or
     maximum on that axis.
   - The box must be at most 16 blocks on every axis and must not cross a chunk border on the x or z axis.
   - It must not overlap another box. The controller looks for **unbound** ports in its own chunk column, within
     ±15 blocks vertically. There must be exactly one of each kind.
2. A port's **facing points into the box**. When you place a port, it faces the way you are looking. Inside the box,
   connect your line so that the `input_port` pushes into the first machine and the last machine inserts into the
   `output_port`.
3. Remove every way the box could leak. No hopper, dropper, crafter, pipe or comparator outside the box may touch a
   machine inside it. All traffic must go through the two ports.

### Activating

- **Right-click the controller with an empty hand**, or give it a **redstone rising edge**.
- What follows:
  - **AUDIT**: the box is checked once. If it fails, it goes to **REJECTED**. The chat and Jade show the reason
    and the offending coordinates.
  - **PREWARM**: the box is isolated from the outside world, and the line keeps running through the proxy ports.
  - **SAMPLING**: two consecutive steady measurement windows are compared.
  - **SEALED**: every block entity inside the box sleeps, and the black box moves items between the two ports every
    `pollTicks`.
- Activating again while the box is PREWARM, SAMPLING or SEALED cancels or unseals it, and the box returns to
  INACTIVE.
- Unsealing loses nothing. This applies when you activate again, when the controller is removed in any way (broken,
  blown up, `/setblock`, moved by a piston), and when you run `/freezefactory unsealall`. Machines resume exactly where
  they stopped.
- A sealed box survives a save and reload.

With [Jade](https://modrinth.com/mod/jade) installed, looking at any block of a box shows three lines: the state,
the throughput per minute, and how many block entities are sleeping.

## Operator commands (permission level 2)

| Command | Effect |
|---|---|
| `/freezefactory bench <n>` | Builds `n` (1–64) standard benchmark boxes, one per chunk, in a grid next to you, at your feet level. |
| `/freezefactory unsealall` | Emergency unseal: every box that is not INACTIVE, in every loaded chunk of every dimension, is unfrozen and de-isolated, and set to INACTIVE. |

Each benchmark box contains:

- 24 furnaces that smelt oak logs into charcoal and also burn logs as fuel.
- An ingredient hopper chain, a fuel hopper chain, and a collector chain, about 170 block entities per box. So
  `bench 12` gives roughly 2000 active block entities.
- The controller, both ports, three supply chests full of logs that feed the input port, and a collection chest under
  the output port.

To compare MSPT, record it before sealing, then right-click each controller and record it again once every box
reaches SEALED.

## Error statement (§2.5.6)

The **long-run expected throughput equals the throughput measured during sampling**. For each resource, the relative
error is bounded by about `1 / (sampled count)`. You control it with `minCount` and `windowTicks`, which set how many
items each measurement window must contain. The black box uses cumulative targets
(`floor(rate × elapsed) − already moved`) rather than batching. Its output therefore never drifts from the recipe by
more than one item per resource. It never bursts, and it never runs while the box is unloaded.

These deviations are known and accepted:

- **Fuel accounting (`litTime`)**: the fuel already burning inside a furnace when a window starts or ends is not
  counted. The measured fuel cost can therefore be off by part of one fuel item per machine.
- **Furnace experience**: furnaces do not collect experience while sealed.

## Configuration

`prewarmTicks` (600), `windowTicks` (1200), `minCount` (8), `tolerance` (0.10), `maxStallRatio` (0.02),
`maxSamplingTicks` (12000), `pollTicks` (20), `backlogPolls` (1).
