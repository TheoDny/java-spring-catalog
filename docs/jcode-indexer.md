# JCodeIndexer

AST index of this Spring API for AI assistants ([Lincoln-cn/JCodeIndexer](https://github.com/Lincoln-cn/JCodeIndexer) v2.1.1). Requires **Java 21+**.

## Install (once per machine)

From the repository root:

```powershell
pwsh -File scripts/install-jcode-indexer.ps1
```

That downloads `tools/jcode-indexer/java-code-indexer.jar` (gitignored) and builds `.jindexer/index.db`. Pin the release in `tools/jcode-indexer/VERSION`.

Cursor loads the MCP server from [`.cursor/mcp.json`](../.cursor/mcp.json). Reload MCP / restart the agent after the JAR exists. Indexing while the MCP server runs is the `reindex` tool, or:

```powershell
java -jar tools/jcode-indexer/java-code-indexer.jar --project-root . --index
java -jar tools/jcode-indexer/java-code-indexer.jar --project-root . --status
```

Config: [`.jindexer/config.yaml`](../.jindexer/config.yaml). Commit that file. Do not commit `index.db`.

## When to query it

Prefer the `jcode-indexer` MCP tools over a repo-wide grep when locating symbols, Spring routes, bean graphs, Gradle deps, or YAML/env keys. Then open the returned files. Behaviour, HTTP contracts, and schema stay in `docs/` (see `AGENTS.md`).
