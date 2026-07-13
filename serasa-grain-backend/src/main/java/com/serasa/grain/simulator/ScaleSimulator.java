package com.serasa.grain.simulator;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Random;
import java.util.concurrent.Executors;

/**
 * Simulador de ESP32 para testes manuais.
 * Uso: java ... ScaleSimulator &lt;baseUrl&gt; &lt;scaleId&gt; &lt;plate&gt; &lt;apiKey&gt; &lt;targetWeight&gt;
 */
public class ScaleSimulator {

    public static void main(String[] args) throws Exception {
        if (args.length < 5) {
            System.err.println("Uso: ScaleSimulator <urlBase> <idBalanca> <placa> <chaveApi> <pesoAlvo>");
            System.exit(1);
        }
        String baseUrl = args[0];
        String scaleId = args[1];
        String plate = args[2];
        String apiKey = args[3];
        double targetWeight = Double.parseDouble(args[4]);
        Random random = new Random();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        var executor = Executors.newSingleThreadScheduledExecutor();
        executor.scheduleAtFixedRate(() -> {
            double noise = random.nextGaussian() * 3.0;
            double weight = targetWeight + noise;
            String body = String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"%.2f\"}",
                    scaleId, plate, weight);
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/v1/weighings/ingest"))
                        .header("Content-Type", "application/json")
                        .header("X-Scale-Api-Key", apiKey)
                        .header("X-Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                System.out.printf("peso=%.2f status=%d%n", weight, response.statusCode());
            } catch (Exception e) {
                System.err.println("Erro: " + e.getMessage());
            }
        }, 0, 100, java.util.concurrent.TimeUnit.MILLISECONDS);

        Thread.sleep(15000);
        executor.shutdownNow();

        // Simula caminhão saindo
        HttpRequest emptyRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/weighings/ingest"))
                .header("Content-Type", "application/json")
                .header("X-Scale-Api-Key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(
                        String.format("{\"id\":\"%s\",\"plate\":\"%s\",\"weight\":\"100\"}", scaleId, plate)))
                .build();
        client.send(emptyRequest, HttpResponse.BodyHandlers.ofString());
        System.out.println("Simulação concluída.");
    }
}
