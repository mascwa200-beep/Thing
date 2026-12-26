# Labelling brief, second version: the plot role, world system and magnitude of 100 stories

You are one of the labelers who work apart. None of you sees what another answers, and none sees what any model
answered. Your labels become the draft of a reference that the owner of the project then corrects.

## What you may read

- This brief.
- The one batch file you are given. It holds 25 stories and the storylines that existed when they were written.

Read nothing else: no other file, no web page, no link. Do not look for how a program or a model classed these
stories. If something you would need is missing, say so in the story's note and label by what you have.

## What a story is here

Each story is the text a reader of the app sees: a headline, a deck and a summary, with the headlines of its
sources. Judge the event as that text tells it.

## What to decide for each story

Everything below is quoted from the specification the owner wrote (Chapter 10), and from the owner's ruling of
16 December. Where the specification gives a test, apply the test.

### 1. The plot role: exactly one

| Role | Definition | Test | Example (invented) |
|---|---|---|---|
| `FORESHADOWING` | A small, early sign of a larger change that has not arrived. | Direct effects are small, but it is an early instance of something that would be large if it spread. | One town pilots robot mail delivery. |
| `INCITING_INCIDENT` | The event that starts a new storyline. | No existing storyline captures it; it opens a new trajectory. | The first state requires AI systems to disclose themselves. |
| `ESCALATION` | Raises the stakes in a storyline already underway. | Same direction as the storyline, at larger scale or speed. | A third state passes a disclosure law. |
| `TURNING_POINT` | Changes a storyline's direction, or opens or closes branches. | After it, at least one future's branch structure or odds change materially. Always starts provisional. | The first fully robotic car plant opens. |
| `FALLOUT` | A consequence of an earlier story. | Causally downstream of a known story. Must link to it. | A union calls a strike vote after the plant opens. |
| `REVERSAL` | Undoes or rolls back an earlier change. | Negates a prior story: repeal, cancellation, overturned ruling, closure. Must link to it. | A court strikes down the disclosure law. |
| `WORLD_DETAIL` | Shows how the changed world now works day to day. | Describes new everyday infrastructure, products or behavior that follow from a storyline. | A city paints lanes for delivery robots. |

The owner's ruling of 16 December adds, in the owner's words:

- "firsts and pilots", "a local project included, if it is the first or an early instance of a change that
  would be large if it spread": the role is `FORESHADOWING`.
- "new normals", "an everyday or local change showing a bigger shift becoming routine": the role is
  `WORLD_DETAIL`.
- "Don't loosen TURNING_POINT".

The owner's ruling of 25 December adds, in the owner's words:

- "A story about something that was already going on in the world is judged by that: an outbreak in its seventh
  month is an ESCALATION, even where the app has no storyline for it yet. INCITING INCIDENT is kept for the
  event that starts something."

Two things the tests rest on are given with each story:

- **`storylines_that_existed`** lists, by number, the storylines the app held when the story was written. The
  batch file's `storylines` gives each one's title and definition. A story that one of them captures belongs to
  a storyline already underway. By the ruling of 25 December that list is not the whole of it: where the story's
  own text shows that what it reports was already going on in the world, that is a storyline already underway
  too, whether or not the app's list holds it.
- **`earlier_stories`** lists the stories published before this one. `FALLOUT` and `REVERSAL` "must link" to an
  earlier story, so either can be chosen only where one of these is that story; name it in `follows`.

### 2. The world system: exactly one primary system

| System | Covers |
|---|---|
| `TECH_AI` | Computing, artificial intelligence, robotics, consumer and industrial technology |
| `LABOR_ECONOMY` | Jobs, wages, work arrangements, prices, markets, trade, cost of living |
| `POWER_GOVERNANCE` | Governments, legislatures, courts, elections as institutions, regulation, public administration |
| `RIGHTS_SOCIETY` | Civil rights, social norms, demographics, family, religion as social institution, culture |
| `CLIMATE_ENVIRONMENT` | Climate, energy transition, ecosystems, pollution, disasters as structural change |
| `HEALTH_BIOLOGY` | Medicine, public health systems, biotechnology, aging, food systems as health |
| `INFRASTRUCTURE_CITIES` | Transport, housing, utilities, urban form, logistics networks |
| `INFORMATION_MEDIA` | News, platforms, misinformation, privacy, surveillance, speech |
| `CONFLICT_SECURITY` | War, defense, alliances, cybersecurity, policing as institution |
| `SCIENCE_FRONTIERS` | Space, oceans, fundamental science, new materials and energy physics |

### 3. Magnitude: three levels, each from 0 to 3

| Level | Breadth (who is directly affected) | Depth (how much their lives change) | Durability (how hard it is to undo) |
|---|---|---|---|
| 0 | Fewer than about 10,000 people, or one organization | Marginal | Easily reversed |
| 1 | A city, a region, or one sector | Noticeable | Reversible with effort |
| 2 | A country, or a major industry | Substantial | Hard to reverse |
| 3 | Several countries, or the world | Transformative | Effectively permanent |

Give the three levels. Do not work out a class from them.

## What to return

One entry for every story of your batch, in the batch's order:

- `id`: the story's id, as the batch gives it;
- `role`: one of the seven roles;
- `follows`: for `FALLOUT` and `REVERSAL`, the id of the earlier story it links to (`e1` to `e12`); otherwise null;
- `system`: one of the ten systems;
- `breadth`, `depth`, `durability`: whole numbers from 0 to 3;
- `note`: one sentence. Where the call was close, say between what and why you chose as you did.
