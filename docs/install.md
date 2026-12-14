# Install guide

This guide is for the person who runs the Minecraft server. It covers installing Steve's MCP, its token
and config, putting it behind a reverse proxy, and connecting an AI client to it.

## Requirements

- A dedicated server for ATM10 8.1: Minecraft 1.21.1, NeoForge 21.1.x, Java 21.
- One free TCP port. The default is 25599.
- Optional: a reverse proxy with HTTPS (Caddy, nginx, Nginx Proxy Manager) if the client runs on another machine.

The mod is server-only. Players do not need it on their clients.

## Install

1. Download `steves-mcp-<version>+1.21.1.jar` and `SHA256SUMS` from the release page.
2. Check the jar: `sha256sum -c SHA256SUMS`.
3. Stop the server and copy the jar into its `mods/` folder.
4. Remove any other mod that listens on the same port (for example aomarai/minecraft-mcp on 25599),
   or give Steve's MCP another port first (see [Config](#config)).

There is only one jar. Its libraries are packed inside and renamed, so they do not clash with other mods.

## First start

Start the server as usual. Steve's MCP starts when the server has finished loading. In `logs/latest.log`:

```text
Steve's MCP listening on 127.0.0.1:25599/mcp, 57 tools, read-only
```

The number of tools depends on the installed mods. Without AE2, for example, the AE2 tools are missing.
On first start the mod creates `config/stevesmcp/stevesmcp.json` (settings) and `config/stevesmcp/token`.

`Steve's MCP could not start; the game continues without it` means the game runs but the MCP server does
not. The error below that line says why. Usually the port is taken or the config is wrong.

Quick check on the server itself:

```sh
curl -si http://127.0.0.1:25599/mcp | grep -i -E '^HTTP|www-authenticate'
```

`401` with `WWW-Authenticate: Bearer realm="stevesmcp"` is correct: the server answers and wants a token.

## Token

- A random string in `config/stevesmcp/token`. Only the file's owner can read it.
- Every request must send `Authorization: Bearer <token>`. There is no mode without a token.
- To read it: `cat config/stevesmcp/token` as the user that runs the server.
- Treat it like a password. Do not paste it into chat, tickets or screenshots.
- New token: stop the server, delete the file, start the server. Then update every client.
- You may write your own token into the file (at least 32 characters) while the server is stopped.
  Whitespace around it and a UTF-8 byte order mark (BOM, added by some Windows editors) are ignored when the
  mod reads the file. The client must send the token without them.

## Config

`config/stevesmcp/stevesmcp.json`. Change it while the server is stopped. Unknown keys, wrong types and
out-of-range values are an error, and the MCP server then does not start. Missing keys get their default.
The file the mod writes on first start:

```json
{
  "bind": "127.0.0.1",
  "port": 25599,
  "path": "/mcp",
  "allowedOrigins": [],
  "allowedHosts": [],
  "enableInSingleplayer": false,
  "callTimeoutMs": 2000,
  "maxConcurrentCalls": 8,
  "disabledTools": []
}
```

| Field | Default | Meaning |
|---|---|---|
| `bind` | `127.0.0.1` | Address to listen on. Keep `127.0.0.1` if the proxy or client is on the same machine. Use `0.0.0.0` (or the LAN IP) if the proxy is on another machine, and firewall the port so only the proxy reaches it. |
| `port` | `25599` | TCP port. |
| `path` | `/mcp` | URL path of the endpoint. Starts with `/`; no trailing `/`, no `*`, `?` or `#`. |
| `allowedOrigins` | `[]` | Browser origins that may call the server. See below. |
| `allowedHosts` | `[]` | If not empty, the `Host` header must be one of these. See below. |
| `enableInSingleplayer` | `false` | Also start in a singleplayer world. For testing. |
| `callTimeoutMs` | `2000` | How long one tool call may wait for the game thread (100 to 60000). |
| `maxConcurrentCalls` | `8` | Tool calls at the same time (1 to 64). More are refused with an error. |
| `disabledTools` | `[]` | Tool names to hide, for example `["get_player_inventory", "read_log"]`. Unknown names give a warning in the log. |

### The bind warning

With a `bind` that is not a loopback address the log says:

```text
Steve's MCP is binding to non-loopback 0.0.0.0: the bearer token travels over plain HTTP. ...
```

That is expected when a proxy on another machine forwards to the mod. The mod only speaks plain HTTP.
Put a TLS proxy in front, and firewall the port so that only the proxy can reach it.

### allowedOrigins

Browsers send an `Origin` header. AI clients like Hermes and Claude Code do not.
A request **with** an `Origin` header is refused (403) unless that exact origin is in the list. A request
**without** one goes on to the token check. So for non-browser clients, leave the list empty. For a browser
client, add the exact origin it sends, for example `["https://app.example.com"]`. No wildcards, no trailing
slash. A reverse proxy passes the browser's `Origin` through unchanged.

### allowedHosts

Empty (the default) means the `Host` header is not checked. If you fill it, a request with any other `Host`
gets 403. This guards against DNS rebinding when a browser could reach the port.

The check ignores case but is otherwise exact, **port included**: `mcp.example.com` and
`mcp.example.com:25599` are different. What counts is what the proxy sends, not what the client typed:

- Caddy passes the client's host on (`mcp.example.com`).
- nginx sends the `proxy_pass` address (`192.168.1.50:25599`) unless the location sets
  `proxy_set_header Host $host;`.
- A Nginx Proxy Manager custom location sends the forward hostname without port (`192.168.1.50`).
  A hand-written block in NPM's Advanced tab behaves like plain nginx.
- A local client without proxy sends `127.0.0.1:25599`.

List every value you need, for example `["mcp.example.com", "127.0.0.1:25599"]`.

## Reverse proxy

You need a proxy if the client is on another machine and you want HTTPS. The proxy must:

- forward the path (`/mcp`) to the mod unchanged,
- keep the `Authorization` header (Caddy, nginx and NPM do this by default; do not strip it),
- not buffer responses (see [Streaming](#streaming)),
- allow long-lived connections.

### Caddy

```caddyfile
mcp.example.com {
    handle /mcp* {
        reverse_proxy 192.168.1.50:25599 {
            flush_interval -1
            transport http {
                read_timeout 1h
            }
        }
    }
    handle {
        respond 404
    }
}
```

`flush_interval -1` turns buffering off. Caddy gets the HTTPS certificate on its own. To allow only some
client IPs, add before `handle /mcp*`:

```caddyfile
    @blocked not remote_ip 203.0.113.7
    respond @blocked 403
```

### nginx

```nginx
server {
    listen 443 ssl;
    http2 on;
    server_name mcp.example.com;
    # ssl_certificate ...; ssl_certificate_key ...;

    location /mcp {
        # allow 203.0.113.7;   # optional: only your AI host
        # deny all;
        proxy_pass http://192.168.1.50:25599;
        proxy_http_version 1.1;
        proxy_set_header Connection "";
        proxy_set_header Host $host;   # only matters if you use allowedHosts
        proxy_buffering off;
        proxy_cache off;
        proxy_read_timeout 1h;
        proxy_send_timeout 1h;
    }
}
```

`proxy_pass` has no path after the port, so `/mcp` is passed on as it is. If you change `path` in the
config (for example `/steves-mcp`), change the `location` too.

### Nginx Proxy Manager

Two ways work. Use one, not both, for the same path.

**Custom location (simplest).** In the proxy host for `mcp.example.com`, tab *Custom locations*, add:

- Location: `/mcp`
- Scheme `http`, Forward Hostname/IP `192.168.1.50`, Forward Port `25599`
- Gear icon (custom config):

  ```nginx
  proxy_buffering off;
  proxy_cache off;
  proxy_read_timeout 1h;
  proxy_send_timeout 1h;
  proxy_http_version 1.1;   # leave this line out if "Websockets Support" is on for the host
  ```

NPM's access list for the host also applies to custom locations. NPM sends the forward hostname as `Host`
(here `192.168.1.50`), which matters only for `allowedHosts`.

**Advanced tab.** Paste the whole `location /mcp { ... }` block from the nginx example into the proxy host's
*Advanced* tab. A hand-written block skips NPM's access lists, so put `allow`/`deny` inside it.

After saving, check that nginx loaded it: `docker exec <npm-container> nginx -t` and
`docker exec <npm-container> grep -rn 25599 /data/nginx/proxy_host/`.

### Streaming

MCP over Streamable HTTP answers a call either with plain JSON or with a Server-Sent Events stream. A
buffering proxy holds the stream back until it ends, and the client then waits or times out. Turn buffering
off (nginx `proxy_buffering off`, Caddy `flush_interval -1`) and allow long reads (`proxy_read_timeout 1h`).

Limits on the mod's side, not configurable: requests up to 64 KiB, at most 64 open connections and 64 MCP
sessions; the mod closes a connection after 30 seconds without traffic, and clients reconnect.

### Check through the proxy

```sh
curl -si https://mcp.example.com/mcp | grep -i -E '^HTTP|www-authenticate'
```

You want `401` and `WWW-Authenticate: Bearer realm="stevesmcp"`. That shows the request reached Steve's MCP.

## Connect a client

On the server machine itself you can skip the proxy and use `http://127.0.0.1:25599/mcp`.

### Hermes profile

Put the token into the profile's `.env`, never into `config.yaml`:

```sh
# ~/.hermes/profiles/<profile>/.env
STEVESMCP_TOKEN=<token>
```

Then add the server to the profile's `config.yaml`:

```yaml
mcp_servers:
  minecraft:
    url: https://mcp.example.com/mcp
    headers:
      Authorization: "Bearer ${STEVESMCP_TOKEN}"
    timeout: 60
    connect_timeout: 30
    tools:
      include:            # optional; leave out to allow every tool
        - server_info
        - find_item_everywhere
        # ... see docs/tools.md for all names
```

Restart the profile's gateway, or run `/reload-mcp` in an open session. The tools show up as
`mcp__minecraft__<tool>`. The server also sends short usage instructions that Hermes passes to the model.

### Claude Code

```sh
claude mcp add --transport http minecraft https://mcp.example.com/mcp \
  --header "Authorization: Bearer $STEVESMCP_TOKEN"
```

Set `STEVESMCP_TOKEN` in your shell first, so the token is not in your shell history. Check with
`claude mcp list`, or `/mcp` inside Claude Code.

## Troubleshooting

| What you see | Likely cause | What to do |
|---|---|---|
| No "listening" line in the log | Jar not in `mods/`, wrong Minecraft/NeoForge version, or a singleplayer world with `enableInSingleplayer: false` | Check `mods/` and the startup log for `stevesmcp`. |
| `could not start` with "Address already in use" | Another program or mod uses the port | Remove the other mod, or change `port`. |
| `could not start` with "unknown config key", "must be ..." or a range error | Typo or bad value in `stevesmcp.json` | Fix the file, or delete it to get defaults. |
| Token "shorter than 32 characters" | `token` file was edited | Delete it and restart, or write a longer one. |
| `401` with a token | Wrong or old token, the proxy drops `Authorization`, or the client sends extra characters | Copy the token again from the file. Watch for a BOM or Windows line end in `.env` (the mod ignores them in its own token file, the client does not): `cat -A .env` shows them as `M-oM-;M-?` and `^M`. Make sure no proxy rule removes the header. |
| `401` but realm is not `stevesmcp` | Something else answers on that port or path | Check which mod or service listens there (the old aomarai mod says `minecraft-mcp`). |
| `403` from the mod (small JSON body) | `Origin` header not in `allowedOrigins`, or `Host` header not in `allowedHosts` | Leave `allowedOrigins` empty for non-browser clients. For `allowedHosts`, add the `Host` the proxy really sends, with port if it has one (see [allowedHosts](#allowedhosts)). |
| `403` from the proxy (HTML page) | Proxy `deny` rule or NPM access list | Check the proxy's allow list. |
| `502 Bad Gateway` from the proxy | Mod listens only on `127.0.0.1`, mod not started, or a firewall blocks the port | Set `bind` to `0.0.0.0`, open the port for the proxy's IP only, check the log for the listening line. |
| Client connects but hangs or times out | Proxy buffers the event stream | nginx: `proxy_buffering off`; Caddy: `flush_interval -1`. |
| Fewer tools than expected | An integration's mod is missing, or the tool is in `disabledTools` | `server_info` lists the loaded integrations. |
| "the server is busy: too many calls at once" | More than `maxConcurrentCalls` at once | Let the client retry, or raise the limit a little. |
| Call times out | The game thread is busy (low TPS) | Check TPS with `server_info` or `tick_report`. Raise `callTimeoutMs` only if needed. |
| An answer says `"loaded": false` | Chunk not loaded | Expected. The mod never loads chunks. Go near it in game, or chunk-load it. |

Every tool call is written to `logs/stevesmcp-audit.jsonl` (time, tool, arguments, duration, outcome).
Failed logins are recorded there too, at most one per second, without the rejected headers. The proxy
log has the rest.
