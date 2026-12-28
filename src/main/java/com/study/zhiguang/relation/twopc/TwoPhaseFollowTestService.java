package com.study.zhiguang.relation.twopc;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ThreadLocalRandom;

/** Synchronously writes both sides of a test follow relation in one JTA/XA transaction. */
@Service
@Profile("twopc")
public class TwoPhaseFollowTestService {
    private final JdbcTemplate mysql;
    private final JdbcTemplate postgres;

    public TwoPhaseFollowTestService(@Qualifier("mysql2pcJdbcTemplate") JdbcTemplate mysql,
                                     @Qualifier("postgres2pcJdbcTemplate") JdbcTemplate postgres) {
        this.mysql = mysql;
        this.postgres = postgres;
    }

    @Transactional(transactionManager = "transactionManager", rollbackFor = Exception.class)
    public boolean follow(long fromUserId, long toUserId) {
        if (fromUserId == toUserId) {
            throw new IllegalArgumentException("A user cannot follow themselves");
        }

        long id = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
        int followingRows = mysql.update("""
                INSERT INTO following (id, from_user_id, to_user_id, rel_status, created_at, updated_at)
                VALUES (?, ?, ?, 1, NOW(3), NOW(3))
                ON DUPLICATE KEY UPDATE rel_status=VALUES(rel_status), updated_at=VALUES(updated_at)
                """, id, fromUserId, toUserId);

        int followerRows = postgres.update("""
                INSERT INTO test_follower (id, to_user_id, from_user_id, rel_status, created_at, updated_at)
                VALUES (?, ?, ?, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (to_user_id, from_user_id)
                DO UPDATE SET rel_status=1, updated_at=CURRENT_TIMESTAMP
                """, id, toUserId, fromUserId);

        if (followingRows <= 0 || followerRows <= 0) {
            throw new IllegalStateException("One of the 2PC participants did not write the follow relation");
        }
        return true;
    }

    @Transactional(transactionManager = "transactionManager", rollbackFor = Exception.class)
    public boolean unfollow(long fromUserId, long toUserId) {
        if (fromUserId == toUserId) {
            throw new IllegalArgumentException("A user cannot unfollow themselves");
        }

        int followingRows = mysql.update("""
                UPDATE following
                SET rel_status=0, updated_at=NOW(3)
                WHERE from_user_id=? AND to_user_id=? AND rel_status=1
                """, fromUserId, toUserId);

        int followerRows = postgres.update("""
                UPDATE test_follower
                SET rel_status=0, updated_at=CURRENT_TIMESTAMP
                WHERE from_user_id=? AND to_user_id=? AND rel_status=1
                """, fromUserId, toUserId);

        if (followingRows <= 0 || followerRows <= 0) {
            throw new IllegalStateException("One of the 2PC participants did not cancel the follow relation");
        }
        return true;
    }
}
