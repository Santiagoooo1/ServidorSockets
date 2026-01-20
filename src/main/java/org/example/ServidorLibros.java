package org.example;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ServidorLibros {
    public static void main(String[] args) {
        int puerto = 8080;

        try (ServerSocket socketEscucha = new ServerSocket(puerto)) {
            System.out.println("Servidor HTTP iniciado en el puerto " + puerto);

            while (true) {
                Socket conexionCliente = socketEscucha.accept();
                System.out.println("Nueva conexión recibida.");

                new Thread(new PeticionBook(conexionCliente)).start();
            }
        } catch (IOException e) {
            System.err.println("Error al iniciar el servidor: " + e.getMessage());
        }
    }
}

