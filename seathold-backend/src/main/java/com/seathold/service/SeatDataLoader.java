package com.seathold.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seathold.model.Seat;
import com.seathold.model.SeatStatus;
import com.seathold.repository.SeatRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Instant;
import java.util.*;

@Component
public class SeatDataLoader {

    private final SeatRepository seatRepository;
    private final ObjectMapper objectMapper;

    public SeatDataLoader(SeatRepository seatRepository, ObjectMapper objectMapper) {
        this.seatRepository = seatRepository;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void loadSeats() throws Exception {
        if (seatRepository.count() > 0) {
            return;
        }

        InputStream is = new ClassPathResource("seats.json").getInputStream();
        JsonNode root = objectMapper.readTree(is);
        JsonNode rowsNode = root.path("rows");

        Set<String> validRows = Set.of("A", "B", "C", "D");
        Map<String, Seat> cleanSeats = new LinkedHashMap<>();

        for (JsonNode rowNode : rowsNode) {
            String rowLetter = rowNode.path("row").asText("").trim().toUpperCase();
            if (!validRows.contains(rowLetter)) {
                continue;
            }

            int basePrice = parsePrice(rowNode.get("basePrice"), 0);
            if (basePrice <= 0 && rowNode.has("basePricePaise")) {
                basePrice = rowNode.path("basePricePaise").asInt(0) / 100;
            }

            Map<Integer, Seat> rowSeatMap = new HashMap<>();
            for (JsonNode seatNode : rowNode.path("seats")) {
                int seatNum = parseInt(seatNode.get("seat"), -1);
                if (seatNum < 1 || seatNum > 8) {
                    continue;
                }

                String rawId = seatNode.path("id").asText("").trim().toUpperCase().replace("-", "");
                String expectedId = rowLetter + seatNum;
                if (!rawId.isEmpty() && !rawId.equals(expectedId)) {
                    continue;
                }

                if (rowSeatMap.containsKey(seatNum)) {
                    continue;
                }

                int price = parsePrice(seatNode.get("price"), basePrice);
                if (price <= 0) {
                    price = basePrice;
                }

                String rawStatus = seatNode.path("status").asText("AVAILABLE").trim().toUpperCase();
                SeatStatus status = SeatStatus.AVAILABLE;
                if ("SOLD".equals(rawStatus) || "BOOKED".equals(rawStatus) || "BROKEN".equals(rawStatus)) {
                    status = SeatStatus.BOOKED;
                } else if ("HOLD".equals(rawStatus)) {
                    String expStr = seatNode.path("holdExpiresAt").asText(null);
                    if (expStr != null && Instant.parse(expStr).isAfter(Instant.now())) {
                        status = SeatStatus.HELD;
                    }
                }

                rowSeatMap.put(seatNum, new Seat(expectedId, rowLetter, seatNum, price, status));
            }

            for (int num = 1; num <= 8; num++) {
                String id = rowLetter + num;
                Seat seat = rowSeatMap.getOrDefault(num, new Seat(id, rowLetter, num, basePrice, SeatStatus.AVAILABLE));
                cleanSeats.put(id, seat);
            }
        }

        seatRepository.saveAll(cleanSeats.values());
    }

    private int parsePrice(JsonNode node, int defaultVal) {
        if (node == null || node.isNull()) return defaultVal;
        if (node.isNumber()) return node.asInt();
        String cleaned = node.asText().replaceAll("[^0-9-]", "");
        try {
            return Integer.parseInt(cleaned);
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private int parseInt(JsonNode node, int defaultVal) {
        if (node == null || node.isNull()) return defaultVal;
        if (node.isNumber()) return node.asInt();
        try {
            return Integer.parseInt(node.asText().trim());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }
}
