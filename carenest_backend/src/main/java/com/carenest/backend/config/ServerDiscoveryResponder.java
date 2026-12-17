package com.carenest.backend.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Responds to UDP LAN discovery broadcasts from CareNest Mobile / Watch apps so devices
 * on any shared Wi-Fi network can automatically locate the backend HTTP port without manual IP edits.
 */
@Slf4j
@Component
public class ServerDiscoveryResponder {

    private static final String DISCOVERY_MAGIC = "CARENEST_DISCOVER";

    @Value("${carenest.discovery.enabled:true}")
    private boolean enabled;

    @Value("${carenest.discovery.udp-port:48080}")
    private int udpPort;

    @Value("${server.port:8080}")
    private int serverPort;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private DatagramSocket socket;
    private Thread listenerThread;

    @PostConstruct
    public void start() {
        if (!enabled) {
            return;
        }
        try {
            socket = new DatagramSocket(udpPort, InetAddress.getByName("0.0.0.0"));
            socket.setBroadcast(true);
        } catch (IOException ex) {
            log.warn("LAN UDP discovery listener could not bind port {} ({}); continuing without UDP beacon",
                    udpPort, ex.getMessage());
            return;
        }

        running.set(true);
        listenerThread = new Thread(this::listenLoop, "carenest-udp-discovery");
        listenerThread.setDaemon(true);
        listenerThread.start();
        log.info("CareNest LAN UDP discovery listening on port {} (HTTP port {})", udpPort, serverPort);
    }

    private void listenLoop() {
        byte[] buffer = new byte[256];
        byte[] replyPayload = ("{\"service\":\"carenest-backend\",\"port\":" + serverPort + "}")
                .getBytes(StandardCharsets.UTF_8);

        while (running.get() && socket != null && !socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String text = new String(packet.getData(), packet.getOffset(), packet.getLength(),
                        StandardCharsets.UTF_8).trim();
                if (!text.startsWith(DISCOVERY_MAGIC)) {
                    continue;
                }
                DatagramPacket response = new DatagramPacket(
                        replyPayload,
                        replyPayload.length,
                        packet.getAddress(),
                        packet.getPort());
                socket.send(response);
            } catch (IOException ex) {
                if (running.get()) {
                    log.debug("LAN UDP discovery receive error: {}", ex.getMessage());
                }
            }
        }
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }
}
