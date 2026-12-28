package com.study.zhiguang;

import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.client.CanalConnectors;
import com.alibaba.otter.canal.protocol.CanalEntry;
import com.alibaba.otter.canal.protocol.Message;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.sql.*;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public class CanalOutboxPlainJUnitTest {

    private static final String JDBC_URL =
            "jdbc:mysql://127.0.0.1:3306/zhiguang?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8";
    private static final String JDBC_USER = "root";
    private static final String JDBC_PASSWORD = "200206";

    private static final String CANAL_HOST = "127.0.0.1";
    private static final int CANAL_PORT = 11111;
    private static final String CANAL_DESTINATION = "example";
    private static final String CANAL_USERNAME = "";
    private static final String CANAL_PASSWORD = "";
    private static final String SUBSCRIPTION = "zhiguang\\.outbox";

    private CanalConnector connector;

    @AfterEach
    void tearDown() {
        if (connector != null) {
            try {
                connector.disconnect();
                System.out.println("[TEST] Canal disconnected.");
            } catch (Exception ignored) {
            }
        }
    }

    @Test
    void shouldReceiveInsertEventFromOutbox() throws Exception {
        long testId = System.currentTimeMillis();
        System.out.println("[TEST] testId = " + testId);

        connector = CanalConnectors.newSingleConnector(
                new InetSocketAddress(CANAL_HOST, CANAL_PORT),
                CANAL_DESTINATION,
                CANAL_USERNAME,
                CANAL_PASSWORD
        );

        System.out.println("[TEST] Connecting to Canal...");
        connector.connect();
        System.out.println("[TEST] Canal connected.");

        connector.subscribe(SUBSCRIPTION);
        System.out.println("[TEST] Subscribed: " + SUBSCRIPTION);

        connector.rollback();
        System.out.println("[TEST] rollback done.");

        insertOutboxRow(testId);

        boolean found = pollForInsertEvent(testId, Duration.ofSeconds(15));

        System.out.println("[TEST] found = " + found);
        Assertions.assertTrue(found, "15 秒内没有收到 zhiguang.outbox 的 INSERT 事件");
    }

    private void insertOutboxRow(long id) throws Exception {
        String sql = """
                INSERT INTO outbox (
                    id,
                    aggregate_type,
                    aggregate_id,
                    type,
                    payload,
                    created_at
                ) VALUES (?, ?, ?, ?, CAST(? AS JSON), ?)
                """;

        try (Connection conn = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD);
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, id);
            ps.setString(2, "order");
            ps.setLong(3, 10001L);
            ps.setString(4, "OrderCreated");
            ps.setString(5, "{\"orderId\":10001,\"status\":\"CREATED\"}");
            ps.setTimestamp(6, new Timestamp(System.currentTimeMillis()));

            int rows = ps.executeUpdate();
            System.out.println("[TEST] insert rows = " + rows);
            Assertions.assertEquals(1, rows, "插入 outbox 失败");
        }
    }

    private boolean pollForInsertEvent(long expectedId, Duration timeout) throws Exception {
        Instant deadline = Instant.now().plus(timeout);

        while (Instant.now().isBefore(deadline)) {
            Message message = connector.getWithoutAck(100);
            long batchId = message.getId();
            List<CanalEntry.Entry> entries = message.getEntries();

            System.out.println("[TEST] batchId = " + batchId +
                    ", entryCount = " + (entries == null ? 0 : entries.size()));

            try {
                if (entries == null || entries.isEmpty()) {
                    Thread.sleep(300);
                    continue;
                }

                for (CanalEntry.Entry entry : entries) {
                    System.out.println("[TEST] entryType = " + entry.getEntryType());

                    if (entry.getEntryType() != CanalEntry.EntryType.ROWDATA) {
                        continue;
                    }

                    CanalEntry.RowChange rowChange = CanalEntry.RowChange.parseFrom(entry.getStoreValue());
                    CanalEntry.EventType eventType = rowChange.getEventType();
                    String schema = entry.getHeader().getSchemaName();
                    String table = entry.getHeader().getTableName();

                    System.out.println("[TEST] schema = " + schema + ", table = " + table + ", eventType = " + eventType);

                    if (eventType != CanalEntry.EventType.INSERT) {
                        continue;
                    }

                    if (!"zhiguang".equalsIgnoreCase(schema) || !"outbox".equalsIgnoreCase(table)) {
                        continue;
                    }

                    for (CanalEntry.RowData rowData : rowChange.getRowDatasList()) {
                        Long rowId = null;
                        String type = null;
                        String aggregateType = null;

                        System.out.println("[TEST] ---- after columns ----");
                        for (CanalEntry.Column column : rowData.getAfterColumnsList()) {
                            System.out.println("[TEST] " + column.getName() + " = " + column.getValue());

                            if ("id".equalsIgnoreCase(column.getName())) {
                                rowId = Long.parseLong(column.getValue());
                            } else if ("type".equalsIgnoreCase(column.getName())) {
                                type = column.getValue();
                            } else if ("aggregate_type".equalsIgnoreCase(column.getName())) {
                                aggregateType = column.getValue();
                            }
                        }

                        if (rowId != null && rowId == expectedId) {
                            System.out.println("[TEST] matched expected row id = " + expectedId);
                            Assertions.assertEquals("OrderCreated", type);
                            Assertions.assertEquals("order", aggregateType);
                            return true;
                        }
                    }
                }

                if (batchId != -1) {
                    connector.ack(batchId);
                    System.out.println("[TEST] ack batchId = " + batchId);
                }
            } catch (Exception e) {
                if (batchId != -1) {
                    connector.rollback(batchId);
                    System.out.println("[TEST] rollback batchId = " + batchId);
                }
                throw e;
            }
        }

        return false;
    }
}