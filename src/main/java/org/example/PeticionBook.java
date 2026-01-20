package org.example;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PeticionBook implements Runnable {
    private final Socket socket;

    private static final String DB_URL =
            "jdbc:mysql://localhost:3307/library_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "";

    private final DatabaseManager db = new DatabaseManager(DB_URL, DB_USER, DB_PASS);

    public PeticionBook(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             OutputStream out = socket.getOutputStream()) {

            String requestLine = br.readLine();
            if (requestLine == null || requestLine.isBlank()) return;

            String[] parts = requestLine.split(" ");
            String metodo = parts[0];
            String ruta = parts[1];

            int contentLength = 0;
            String line;
            while ((line = br.readLine()) != null && !line.isEmpty()) {
                if (line.toLowerCase().startsWith("content-length:")) {
                    contentLength = Integer.parseInt(line.split(":", 2)[1].trim());
                }
            }

            String body = "";
            if (contentLength > 0) {
                char[] buf = new char[contentLength];
                int read = br.read(buf);
                if (read > 0) body = new String(buf, 0, read);
            }

            Response resp = procesarRuta(metodo, ruta, body);
            enviarRespuestaHTTP(out, resp.status, resp.json);

        } catch (Exception e) {
            try {
                enviarRespuestaHTTP(socket.getOutputStream(),
                        "500 Internal Server Error",
                        "{\"error\":\"Error interno\"}");
            } catch (IOException ignored) {}
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private Response procesarRuta(String metodo, String ruta, String body) {
        try {

            if (ruta.equals("/books") && metodo.equals("GET")) {
                String json = DatabaseManager.booksToJson(db.getAllBooks());
                return new Response("200 OK", json);
            }

            if (ruta.startsWith("/books/") && metodo.equals("GET")) {
                int id = parseId(ruta);
                Book b = db.getBookById(id);

                if (b == null) return new Response("404 Not Found", "{\"error\":\"no encontrado\"}");
                return new Response("200 OK", b.toJson());
            }

            if (ruta.equals("/books") && metodo.equals("POST")) {
                Book book = parseBookFromJson(body);
                Book created = db.createBook(book);

                return new Response("201 Created", created.toJson());
            }

            if (ruta.startsWith("/books/") && metodo.equals("PUT")) {
                int id = parseId(ruta);
                Book book = parseBookFromJson(body);
                Book updated = db.updateBook(id, book);

                if (updated == null) return new Response("404 Not Found", "{\"error\":\"no encontrado\"}");
                return new Response("200 OK", updated.toJson());
            }

            // DELETE /books/{id}
            if (ruta.startsWith("/books/") && metodo.equals("DELETE")) {
                int id = parseId(ruta);
                boolean ok = db.deleteBook(id);

                if (!ok) return new Response("404 Not Found", "{\"error\":\"no encontrado\"}");
                return new Response("200 OK", "{\"message\":\"eliminado\"}");
            }

            return new Response("404 Not Found", "{\"error\":\"Ruta no encontrada\"}");

        } catch (NumberFormatException e) {
            return new Response("400 Bad Request", "{\"error\":\"ID inválido\"}");
        } catch (SQLException e) {
            e.printStackTrace(); // <-- imprime el error real en consola
            return new Response("500 Internal Server Error",
                    "{\"error\":\"Error de base de datos\"}");
        }
    }

    private int parseId(String ruta) {
        // "/books/5" -> 5
        return Integer.parseInt(ruta.substring("/books/".length()));
    }

    private Book parseBookFromJson(String json) {
        String title = extract(json, "title");
        String author = extract(json, "author");
        int year = Integer.parseInt(extract(json, "year"));

        return new Book(title, author, year);
    }


    private String extract(String json, String key) {
        String pattern = "\"" + key + "\"\\s*:\\s*\"?([^,\"}]+)\"?";
        Matcher m = Pattern.compile(pattern).matcher(json);
        return m.find() ? m.group(1).trim() : "";
    }

    private void enviarRespuestaHTTP(OutputStream out, String status, String content) throws IOException {
        byte[] bodyBytes = content.getBytes(StandardCharsets.UTF_8);

        String headers =
                "HTTP/1.1 " + status + "\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: " + bodyBytes.length + "\r\n" +
                        "Connection: close\r\n" +
                        "\r\n";

        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(bodyBytes);
        out.flush();
    }

    private static class Response {
        String status;
        String json;

        Response(String status, String json) {
            this.status = status;
            this.json = json;
        }
    }
}


