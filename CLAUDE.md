# PcTaskManager: notes for agents

- Never run `m`/`lunch`/soong here to test: `core/run_tests.sh`, `python3 -m unittest discover -s tests` and
  `tools/typecheck.sh` (README, "Tests"). Keep JVMs at -Xmx1.5g or less.
- TDD: test first in `core/tests/*Test.kt`, see it fail, then code. Logic goes in `core/` (no Android);
  `src/` only wires Android and draws.
- Tables over if/else: `SortField` comparators, `VALUE_COLUMNS`, `DIRECTION_*` maps. Names start with an
  English verb or prefix.
- UI text: pt-BR in `res/values-pt`, English in `res/values`; what happened and what to do, no em dash, no
  design explanations (`tests/test_strings.py`).
- Layout reference only: never copy code or assets from other task managers.
- Commits: no AI attribution lines.
