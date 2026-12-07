# Lernen sits beside Sprachen under Sonstiges; both share the learning core

Non-language subjects (Physiologie, Anatomie, Krankheitslehre, Pharmakologie, Notfallmedizin, and any further `Fach`)
live in a dedicated area **Lernen** under Sonstiges rather than turning **Sprachen** (§15) into a generic module.
**Sprachen** stays intact with its lessons, teachers, roots, `Vokabeldatei` sync and `Lernstand` export, and gains the
grammar card types and Arabic generators. Under the hood, both areas share the same FSRS-6, `Teilfrage` scheduling,
and round engine.

## Considered Options

- **Generalize Sprachen into one "Lernbereiche" area**: avoids a second entry in Sonstiges and a second set of top-level
  tables, but would force every existing language screen, routine link, backlog limit, backup migration and vocabulary
  workflow to carry nullable teacher/session/root concepts and risk disrupting live Arabic study data.
- **Attach Lernen to the shared everyday tags (§8)**: would make `Lernen` a fifth tagged kind and reopen
  [ADR 0001](0001-tags-and-checklists-stay-per-kind.md), while polluting everyday routine/to-do/note tags with medical
  terms such as leading symptoms (`Leitsymptom: Thoraxschmerz`) and core physiology concepts.

## Consequences

- **Lernen** starts on a clean `Teilfrage` schema (`Fach`, topics, cards with `quelle`/`stand`, `Teilfragen`, reviews,
  and its own cross-subject `Schlagwörter`), leaving [ADR 0001](0001-tags-and-checklists-stay-per-kind.md) untouched.
- Backlog daily limits ("Grenzen nach einer Pause") stay separate between **Sprachen** and **Lernen**, so a backlog in
  medical subjects never crowds out daily language reviews.
- **Lernbilder** exist only in **Lernen** ([ADR 0007](0007-lernbilder-in-ablage-single-file-backup.md)); **Sprachen** stays
  free of card images.
- The Android app imports only EmilysHub's own **Lerndatei** format (JSON, plus hardened `.zip` bundles carrying
  `lerndatei.json` and images once **Lernbilder** arrive); deterministic PC converters for CSV, Anki `.apkg`, and
  BfArM/WIdO ATC tables live in `tools/` with zero third-party dependencies.
