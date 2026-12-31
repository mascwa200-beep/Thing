# worldstate-engine

The World State backend (`docs/world-state/PLAN.md`): a Kotlin/JVM command-line application that the
`.github/workflows/world-state.yml` workflow runs on a GitHub Actions runner. No app contains it.

```
worldstate-engine health       --env <staging|production> --out <dir>
worldstate-engine publish      --env <staging|production> --dir <dir>
worldstate-engine print-config --env <staging|production>
```

- **`health`** reads the configuration and asks GitHub Models what it will serve. It writes
  `v1.manifest.json` and `v1.flags.json` into `<dir>`. A refused or unreachable service is recorded in
  the manifest and marks the run DEGRADED; it never fails the run.
- **`publish`** puts every `v1.*.json` in `<dir>` on the environment's prerelease, with the manifest
  last. It refuses, in a sentence, with no `GITHUB_TOKEN` or `GITHUB_REPOSITORY` in the environment.
- **`print-config`** prints the merged configuration the engine actually uses.

Exit codes: 0 done; 1 a publish failed part-way; 2 bad arguments or configuration; 3 something the
command needs is missing.

Build and test: `./gradlew :worldstate-engine:test :worldstate-engine:installDist --configure-on-demand`.
The launcher is then `worldstate-engine/build/install/worldstate-engine/bin/worldstate-engine`.

## Configuration (G-05)

The files are in `src/main/resources/worldstate/config/`.

| File | What it is | Edited by |
|---|---|---|
| `default.json` | Appendix B.3 of the specification, values copied exactly | Nobody. Regenerate with `python3 tools/worldstate/extract_default_config.py`; `--check` says whether it still matches, and the workflow runs that check. |
| `owner.json` | The owner's decisions from `docs/world-state/DECISIONS.md` | When a decision changes |
| `staging.json`, `production.json` | One per environment: release tag, phase flags, health checks | When a phase ships |

They are read in that order, each merged over the last:

- Objects merge key by key, so a file only has to name what it changes.
- Anything else, arrays included, replaces.
- A key beginning with `_` is a note, and is dropped when the file is read.

The engine refuses:
- a profile whose `environment` is not the one asked for;
- a release tag outside `world-state`, so it can never write over an app's own release;
- a phase flag it does not know, so a misspelt flag cannot silently stay off.
