# mcp-server

Lets any AI assistant that speaks the [Model Context Protocol](https://modelcontextprotocol.io) use a reader's BookHub: search the catalog, look at the library and keep the reading progress up to date.

It is one standard remote MCP server, not an integration per vendor. Claude, Codex, Gemini CLI and any other client connect to the same address with the same token.

```text
Claude ─┐
Codex  ─┼─ MCP over HTTP + access token ─> mcp-server ─ REST + user session ─> api-gateway ─> services
Gemini ─┘
```

## Tools

| Tool | What it does | Changes data |
|---|---|---|
| `search_books` | searches the catalog by title or author | no |
| `get_book` | author, ISBN and year of one book | no |
| `list_library` | the reader's books, by state or by year finished | no |
| `library_summary` | how many books are in each state | no |
| `yearly_goal` | goal and progress of a year | no |
| `add_book` | adds a catalog book to the library | yes |
| `change_reading_state` | want to read, reading or read | yes |
| `update_progress` | total pages read | yes |

No tool deletes anything. Each tool declares whether it only reads, so a client can ask for confirmation before the others.

## What keeps it portable

- **Standard transport.** Streamable HTTP without sessions: every request stands alone, so a restart does not strand a client.
- **Plain schemas.** Parameters are only text, integers and closed lists of options. Clients differ in the rest of JSON Schema, so a test fails if a tool uses anything else.
- **Separated layers.** `web` holds the tools, `application` the operations BookHub offers, `infrastructure` the HTTP calls. Nothing names a vendor.
- **Tests with the protocol's own client**, the official MCP Java SDK.

## Access

- The client sends `Authorization: Bearer <MCP_ACCESS_TOKEN>`. Anything else gets `401`. The server does not start with a token shorter than 32 characters.
- The server signs in to BookHub with one account and renews the session by itself. The assistant never sees that account.
- **One server is one reader.** Whoever has the token reads and changes that library. Several readers need one server each, or OAuth, which is not built.
- Health and metrics answer on a separate port (`9084`). Publish only `8084`, and only behind HTTPS.

## Configuration

| Variable | Required | Meaning |
|---|---|---|
| `MCP_ACCESS_TOKEN` | yes | token for the clients, at least 32 characters: `openssl rand -hex 32` |
| `BOOKHUB_EMAIL`, `BOOKHUB_PASSWORD` | yes | account whose library the tools use |
| `BOOKHUB_API_URL` | no | gateway address, `http://localhost:8080` by default |
| `BOOKHUB_CONNECT_TIMEOUT`, `BOOKHUB_READ_TIMEOUT` | no | `2s` and `10s` by default |
| `SERVER_PORT`, `MANAGEMENT_PORT` | no | `8084` and `9084` by default |

To run it with the rest of the stack, see "MCP server" in `infrastructure/docker/README.md`.

## Connect a client

The examples use the local address. A client that runs in the cloud, such as claude.ai, needs a public HTTPS address on port 443. Codex and Gemini CLI read the token from the `BOOKHUB_MCP_TOKEN` environment variable.

**Claude Code**

```bash
claude mcp add --transport http bookhub http://localhost:8084/mcp --header "Authorization: Bearer <token>"
```

**claude.ai**: add a custom connector with the public address ending in `/mcp`, and the token as an `Authorization: Bearer` header.

**Codex**, in `~/.codex/config.toml`:

```toml
[mcp_servers.bookhub]
url = "http://localhost:8084/mcp"
bearer_token_env_var = "BOOKHUB_MCP_TOKEN"
```

**Gemini CLI**, in `~/.gemini/settings.json`:

```json
{
  "mcpServers": {
    "bookhub": {
      "type": "http",
      "url": "http://localhost:8084/mcp",
      "headers": { "Authorization": "Bearer ${BOOKHUB_MCP_TOKEN}" }
    }
  }
}
```

**Any other client, or to try it by hand**

```bash
npx @modelcontextprotocol/inspector --cli http://localhost:8084/mcp --transport http \
  --header "Authorization: Bearer <token>" --method tools/list
```

## Tests

`./mvnw -pl services/mcp-server test` from the repository root. BookHub is replaced by a local stub.
