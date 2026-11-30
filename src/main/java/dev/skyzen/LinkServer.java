package dev.skyzen;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * A tiny HTTP server on 127.0.0.1 only (other computers cannot reach it).
 * Built on plain sockets so it works with any Java runtime.
 *
 * GET  /         the Skyzen page (bundled in the mod)
 * GET  /ping     is the game running
 * GET  /alerts   second-screen fishing alert page
 * GET  /fishing  {fishing, seq} for that page
 * POST /open     {"cmd":"/viewauction ..."} opens an auction or bazaar page
 * POST /notify   {"flips":[...]} shows new flips in chat
 * POST /flips    {"flips":[...]} sets the list shown by /sz flips
 */
public final class LinkServer implements Runnable {
	public static final int PORT = 47827;
	private static final int MAX_BODY = 256 * 1024;

	private volatile ServerSocket socket;
	private volatile boolean running;
	private byte[] page;

	public synchronized void start() {
		if (running) return;
		try {
			socket = new ServerSocket(PORT, 16, InetAddress.getLoopbackAddress());
			running = true;
			Thread t = new Thread(this, "Skyzen-Link");
			t.setDaemon(true);
			t.start();
			SkyzenClient.LOGGER.info("[Skyzen] Link running on 127.0.0.1:{}", PORT);
		} catch (IOException e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not start the link on port {}: {}", PORT, e.getMessage());
		}
	}

	public synchronized void stop() {
		running = false;
		try {
			if (socket != null) socket.close();
		} catch (IOException ignored) {
		}
	}

	public boolean isRunning() {
		return running;
	}

	@Override
	public void run() {
		while (running) {
			try {
				Socket s = socket.accept();
				// each request on its own light thread, so the alert page's fast polling never waits behind the big page
				Thread.ofVirtual().name("Skyzen-Link-Request").start(() -> {
					try (s) {
						s.setSoTimeout(4000);
						handle(s);
					} catch (Exception ignored) {
					}
				});
			} catch (Exception e) {
				if (!running) break;
			}
		}
	}

	private void handle(Socket s) throws IOException {
		InputStream in = new BufferedInputStream(s.getInputStream());
		String requestLine = readLine(in);
		if (requestLine == null) return;
		String[] parts = requestLine.split(" ");
		if (parts.length < 2) return;
		String method = parts[0].toUpperCase(Locale.ROOT);
		String path = parts[1];
		int q = path.indexOf('?');
		if (q >= 0) path = path.substring(0, q);

		int length = 0;
		String line;
		while ((line = readLine(in)) != null && !line.isEmpty()) {
			int c = line.indexOf(':');
			if (c > 0 && line.substring(0, c).trim().equalsIgnoreCase("content-length")) {
				try {
					length = Math.max(0, Math.min(MAX_BODY, Integer.parseInt(line.substring(c + 1).trim())));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		String body = new String(in.readNBytes(length), StandardCharsets.UTF_8);
		OutputStream out = s.getOutputStream();

		if (method.equals("OPTIONS")) {
			respond(out, 204, "text/plain", new byte[0]);
			return;
		}
		if (method.equals("GET") && (path.equals("/alerts") || path.equals("/alerts.html"))) {
			byte[] html = alerts();
			if (html == null) respond(out, 404, "text/plain; charset=utf-8", "Page not bundled".getBytes(StandardCharsets.UTF_8));
			else respond(out, 200, "text/html; charset=utf-8", html);
			return;
		}
		if (method.equals("GET") && (path.equals("/") || path.equals("/index.html"))) {
			byte[] html = page();
			if (html == null) respond(out, 404, "text/plain; charset=utf-8", "Page not bundled".getBytes(StandardCharsets.UTF_8));
			else respond(out, 200, "text/html; charset=utf-8", html);
			return;
		}
		String json = switch (method + " " + path) {
			case "GET /ping" -> Flips.ping();
			case "GET /fishing" -> Fishing.state();
			case "POST /open" -> Flips.open(body);
			case "POST /notify" -> Flips.notify(body);
			case "POST /flips" -> Flips.setList(body);
			default -> null;
		};
		if (json == null) respond(out, 404, "application/json", "{\"ok\":false,\"error\":\"not found\"}".getBytes(StandardCharsets.UTF_8));
		else respond(out, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
	}

	private byte[] alertsPage;

	private synchronized byte[] alerts() {
		if (alertsPage != null) return alertsPage;
		try (InputStream in = LinkServer.class.getResourceAsStream("/assets/skyzen/alerts.html")) {
			if (in != null) alertsPage = in.readAllBytes();
		} catch (IOException e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not read the alert page", e);
		}
		return alertsPage;
	}

	private synchronized byte[] page() {
		if (page != null) return page;
		try (InputStream in = LinkServer.class.getResourceAsStream("/assets/skyzen/app.html")) {
			if (in != null) page = in.readAllBytes();
		} catch (IOException e) {
			SkyzenClient.LOGGER.warn("[Skyzen] Could not read the bundled page", e);
		}
		return page;
	}

	private static void respond(OutputStream out, int code, String type, byte[] body) throws IOException {
		String reason = switch (code) {
			case 200 -> "OK";
			case 204 -> "No Content";
			default -> "Not Found";
		};
		String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
				+ "Content-Type: " + type + "\r\n"
				+ "Content-Length: " + body.length + "\r\n"
				+ "Access-Control-Allow-Origin: *\r\n"
				+ "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n"
				+ "Access-Control-Allow-Headers: Content-Type\r\n"
				+ "Access-Control-Allow-Private-Network: true\r\n"
				+ "Cache-Control: no-store\r\n"
				+ "Connection: close\r\n\r\n";
		out.write(head.getBytes(StandardCharsets.US_ASCII));
		out.write(body);
		out.flush();
	}

	private static String readLine(InputStream in) throws IOException {
		ByteArrayOutputStream buf = new ByteArrayOutputStream();
		int b;
		while ((b = in.read()) != -1) {
			if (b == '\n') break;
			if (b != '\r') buf.write(b);
			if (buf.size() > 8192) return null;
		}
		if (b == -1 && buf.size() == 0) return null;
		return buf.toString(StandardCharsets.ISO_8859_1);
	}
}
