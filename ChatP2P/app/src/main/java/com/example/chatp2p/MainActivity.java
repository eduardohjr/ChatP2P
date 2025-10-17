package com.example.chatp2p;

import android.os.Bundle;
import android.util.Log;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;

import java.io.*;
import java.net.*;
import java.util.*;

public class MainActivity extends AppCompatActivity {

    EditText ipField, messageField, usernameField;
    TextView chatView, statusView;
    Button connectButton, sendButton, clearButton;

    Socket socket;
    ServerSocket serverSocket;
    BufferedReader reader;
    PrintWriter writer;

    final int PORT = 23456;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ipField = findViewById(R.id.editTextIP);
        messageField = findViewById(R.id.editTextMessage);
        usernameField = findViewById(R.id.editTextUsername);
        chatView = findViewById(R.id.textChat);
        statusView = findViewById(R.id.textStatus);
        connectButton = findViewById(R.id.buttonConnect);
        sendButton = findViewById(R.id.buttonSend);
        clearButton = findViewById(R.id.buttonClear);

        sendButton.setEnabled(false);

        connectButton.setOnClickListener(v -> startConnection());
        sendButton.setOnClickListener(v -> sendMessage());
        clearButton.setOnClickListener(v -> chatView.setText(""));
    }

    private void startConnection() {
        String ip = ipField.getText().toString().trim();

        if (ip.isEmpty()) {
            setStatus("Waiting for connection...");
            updateChat("No IP provided. Starting as server.");
            new Thread(this::startServer).start();
            return;
        }

        if (isLocalIp(ip)) {
            setStatus("Avoid connecting to your own IP");
            updateChat("Cannot connect to local IP. Aborted.");
            return;
        }

        setStatus("Trying to connect...");

        new Thread(() -> {
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(ip, PORT), 3000);
                setStatus("Connected as client");
                updateChat("Connected to: " + ip);
                setupStreams();
            } catch (IOException e) {
                setStatus("Switching to server mode");
                updateChat("Failed to connect as client. Waiting for incoming connections...");
                startServer();
            }
        }).start();
    }

    private void startServer() {
        try {
            serverSocket = new ServerSocket(PORT);
            socket = serverSocket.accept();
            setStatus("Client connected");
            updateChat("A client has connected.");
            setupStreams();
        } catch (IOException e) {
            updateChat("Server error: " + e.getMessage());
            Log.e("ChatP2P", "Server start error", e);
        }
    }

    private void setupStreams() {
        try {
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(socket.getOutputStream(), true);

            runOnUiThread(() -> sendButton.setEnabled(true));

            new Thread(() -> {
                try {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        updateChat("Peer: " + line);
                    }
                } catch (IOException e) {
                    updateChat("Read error: " + e.getMessage());
                    Log.e("ChatP2P", "Read failure", e);
                }
            }).start();
        } catch (IOException e) {
            updateChat("Stream setup failed: " + e.getMessage());
            Log.e("ChatP2P", "Stream setup error", e);
        }
    }

    private void sendMessage() {
        String username = usernameField.getText().toString().trim();
        String message = messageField.getText().toString().trim();

        if (writer == null || socket == null || !socket.isConnected()) {
            updateChat("Cannot send: not connected.");
            return;
        }

        if (!message.isEmpty()) {
            String formattedMessage = (username.isEmpty() ? "You" : username) + ": " + message;

            new Thread(() -> {
                try {
                    writer.println(formattedMessage);
                    runOnUiThread(() -> {
                        updateChat(formattedMessage);
                        messageField.setText("");
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        updateChat("Send error: " + e.getMessage());
                        Log.e("ChatP2P", "Send message error", e);
                    });
                }
            }).start();
        }
    }

    private void updateChat(String msg) {
        chatView.post(() -> chatView.append("\n" + msg));
    }

    private void setStatus(String msg) {
        statusView.post(() -> statusView.setText(msg));
    }

    private boolean isLocalIp(String ip) {
        try {
            InetAddress target = InetAddress.getByName(ip);
            if (target.isLoopbackAddress()) return true;

            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    if (addresses.nextElement().equals(target)) return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (writer != null) writer.close();
            if (reader != null) reader.close();
            if (socket != null) socket.close();
            if (serverSocket != null) serverSocket.close();
        } catch (IOException e) {
            Log.e("ChatP2P", "Error closing connections: " + e.getMessage());
        }
    }
}