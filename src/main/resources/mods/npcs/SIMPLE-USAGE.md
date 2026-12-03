### Example: `npc_drone.js` with `onDamage`

Below is a real type from the pack, updated only where the new damage hook is needed. Everything else is the original pattern.

```js
// Drop this file in the same mod pack folder as simple_npcs.js.
// It only registers a type. The manager spawns, moves, and destroys.
(function (def) {
  const pack = globalThis.npcPack || (globalThis.npcPack = { queue: [] });
  if (pack.register) pack.register(def);
  else pack.queue.push(def);
})({
  name: "drone",
  locomotion: "fly",
  speed: 3.0,
  rarity: 10,
  visibility: 32,
  size: 0.8,

  onBuild(ctx) {
    const P = NpcPack.part;
    const body = P(ctx.main, ctx.name, "body", 0, 0, 0, 0.8, 0.2, 0.6, 0.4, 0.4, 0.9);
    const r1 = P(ctx.main, ctx.name, "r1", 0.6, 0.2, 0, 0.3, 0.05, 0.3, 0.2, 0.2, 0.2);
    const r2 = P(ctx.main, ctx.name, "r2", -0.6, 0.2, 0, 0.3, 0.05, 0.3, 0.2, 0.2, 0.2);
    const r3 = P(ctx.main, ctx.name, "r3", 0, 0.2, 0.6, 0.3, 0.05, 0.3, 0.2, 0.2, 0.2);
    const r4 = P(ctx.main, ctx.name, "r4", 0, 0.2, -0.6, 0.3, 0.05, 0.3, 0.2, 0.2, 0.2);
    return {
      parts: { body, r1, r2, r3, r4 },
      extra: { spin: 0, hp: 80 }   // hp added for onDamage
    };
  },

  onTick(state, ctx) {
    state.extra.spin += ctx.tpf * 12;
    Scene.setRotation(state.main, 0, state.extra.spin, 0);
  },

  onClick(state) {
    state.destroy = true;
    return "You hit a drone — killed!";
  },

  // NEW — optional; types without this still work
  onDamage(state, amount, reason, ctx) {
    state.extra.hp = (state.extra.hp || 80) - amount;
    if (state.extra.hp <= 0) {
      state.destroy = true;
    }
  }
});
```

---

### 1. The registration IIFE (startup)

```js
(function (def) {
  const pack = globalThis.npcPack || (globalThis.npcPack = { queue: [] });
  if (pack.register) pack.register(def);
  else pack.queue.push(def);
})({ /* type definition object */ });
```

**What this does, line by line:**

| Step | Code | Meaning |
|------|------|---------|
| 1 | `(function (def) { … })({ … })` | Immediately-invoked function. The object literal is passed in as `def`. |
| 2 | `globalThis.npcPack \|\| (… = { queue: [] })` | Get the shared pack object. If the manager has not loaded yet, create a stub with an empty queue. |
| 3 | `if (pack.register) pack.register(def)` | Manager already ran → call `register` now. |
| 4 | `else pack.queue.push(def)` | Manager not ready → queue the definition. When `simple_npcs.js` later sets `pack.register`, it drains the queue. |

This is why load order does not matter. Both files can appear in any order; the type is always registered exactly once.

The manager side of the same contract looks like this:

```js
function register(def) {
  if (!def || !def.name) return;
  TYPES[def.name] = def;
}
pack.register = register;
pack.TYPES = TYPES;
for (const d of pack.queue) register(d);
pack.queue.length = 0;
```

---

### 2. Static fields on the definition

```js
name: "drone",
locomotion: "fly",
speed: 3.0,
rarity: 10,
visibility: 32,
size: 0.8,
```

- **`name`** — unique key. Used in the scene node name (`simple_npcs#drone#42`) and in `state.become`.
- **`locomotion`** — `"fly"` keeps the NPC in the air and skips ground step-up logic.
- **`speed`** — world units per second for the manager’s movement integrator.
- **`rarity`** — weight in the spawn lottery (higher = more common).
- **`visibility`** — base radius for spawn placement and distance unload.
- **`size`** — documentation only; actual geometry comes from `onBuild`.

---

### 3. `onBuild(ctx)` — build once, return durable data

```js
onBuild(ctx) {
  const P = NpcPack.part;
  // … create parts …
  return {
    parts: { body, r1, r2, r3, r4 },
    extra: { spin: 0, hp: 80 }
  };
}
```

- Called when the NPC is first spawned and again after a `state.become`.
- `ctx.main` / `ctx.name` are the root node handle and its string id.
- `NpcPack.part` / `NpcPack.light` attach children and register click mapping.
- Everything you put in the returned `parts` and `extra` is copied onto `state` and lives for the whole lifetime of that NPC instance.

`hp: 80` is new — it is the value `onDamage` will mutate.

---

### 4. `onTick(state, ctx)` — ~2 Hz animation / AI

```js
onTick(state, ctx) {
  state.extra.spin += ctx.tpf * 12;
  Scene.setRotation(state.main, 0, state.extra.spin, 0);
}
```

- `state` is the durable instance (`info` inside the manager).
- `ctx.tpf` is the real delta since the previous manager update.
- Only write persistent data onto `state.extra` (or set `state.destroy` / `state.become`).

---

### 5. `onClick(state, ctx)` — left-click any part

```js
onClick(state) {
  state.destroy = true;
  return "You hit a drone — killed!";
}
```

- Returning a string makes the manager show a short GUI message.
- Setting `state.destroy = true` schedules unload on the next manager pass (and counts a kill if the click path is used).

---

### 6. `onDamage(state, amount, reason, ctx)` — new, optional

```js
onDamage(state, amount, reason, ctx) {
  state.extra.hp = (state.extra.hp || 80) - amount;
  if (state.extra.hp <= 0) {
    state.destroy = true;
  }
}
```

**Call path inside the manager:**

1. Another pack does  
   `Mod.send(JSON.stringify({ messageType: "ranged attack", x, y, z, damage, radius, reason }))`.
2. `simple_npcs.js` receives it via `onReceive`.
3. For every live NPC whose position is inside the sphere `(x,y,z,radius)` it calls:

```js
if (typeof def.onDamage === "function") {
  def.onDamage(info, amount, reason, ctxFor(info, 0, player));
} else {
  // backward-compatible default
  if (amount >= 100) info.destroy = true;
}
```

4. If the type set `state.destroy = true`, the manager destroys the NPC and (for the ranged path) counts a kill.

**Arguments:**

| Argument | Meaning |
|----------|---------|
| `state` | Same durable instance as every other hook |
| `amount` | Damage as percent of human-scale damage (e.g. 80) |
| `reason` | Free string from the sender (`"grenade"`, …) |
| `ctx` | Fresh helper bag (player pos, airAt, etc.) |

Because the hook is optional, every existing type that never defines `onDamage` continues to work unchanged. Only a full 100 % hit kills them under the default rule.

---

### 7. Mental model in one sentence

The IIFE registers a **type definition**; the manager owns **instances** (`state`); each instance carries the `parts` and `extra` you returned from `onBuild`; hooks only mutate that instance or ask the manager to destroy / transform it.
