# ADR-0010 — Expose BookHub to AI assistants through one vendor-neutral MCP server

- **Status**: Accepted
- **Date**: 2026-12-23

## Context

A reader should be able to use BookHub from the AI assistant they already have. Claude, Codex, Gemini CLI and others each have their own extension mechanisms, but all of them support the Model Context Protocol (MCP).

ADR-0002 limits V1 to a gateway and three business services.

## Decision

Add `services/mcp-server`, an optional fifth application built with Spring AI:

- It is an entry point, like the gateway, not a business service. It owns no data and no rules, and calls the public API through the gateway.
- It speaks standard MCP over stateless Streamable HTTP and contains nothing specific to a vendor.
- A fixed bearer token opens it. It uses one BookHub account, so one server serves one reader.
- It offers no tool that deletes.

It uses Spring AI 1.1, the line built for Spring Boot 3.5. Spring AI 2 needs Spring Boot 4.

## Consequences

### Positive

- One implementation works with every MCP client.
- The business services and their security do not change.
- Moving from a personal computer to a host changes only the address.

### Negative

- The server holds the password of the account it uses.
- It cannot serve several readers.
- Clients in the cloud need a public HTTPS address.

## Rejected alternatives

### One integration per assistant

Rejected because it repeats the same work for each vendor and ties BookHub to their formats.

### MCP endpoints inside each business service

Rejected because it spreads one interface over three services and mixes the protocol with the business code.

### OAuth from the start

Rejected for now because there is a single reader. It becomes necessary when several people connect their own accounts to one server.
