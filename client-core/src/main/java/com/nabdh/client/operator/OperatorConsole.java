package com.nabdh.client.operator;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Console for the operators' room. Usage: OperatorConsole [host] [port] [name]
 * With a name, HELLO is sent automatically. Type commands (HELP lists them); QUIT leaves.
 */
public final class OperatorConsole {

    private OperatorConsole() { }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;

        final OperatorClient client = new OperatorClient(host, port, new OperatorClient.Listener() {
            @Override
            public void onLine(String line) {
                System.out.println("< " + line);
            }

            @Override
            public void onClosed() {
                System.out.println("-- connection closed --");
            }
        });
        client.connect();
        if (args.length > 2) {
            client.send("HELLO " + args[2]);
        }
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = stdin.readLine()) != null) {
            client.send(line);
            if ("QUIT".equalsIgnoreCase(line.trim())) {
                break;
            }
        }
        client.awaitClosed(3000);
        client.close();
    }
}
