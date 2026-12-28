package com.study.zhiguang.relation.twopc;

import com.mysql.cj.jdbc.MysqlXADataSource;
import com.atomikos.jdbc.AtomikosDataSourceBean;
import org.postgresql.xa.PGXADataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/** XA resources dedicated to the experimental cross-database follow transaction. */
@Configuration
@Profile("twopc")
public class TwoPhaseFollowConfig {

    @Bean("mysql2pcDataSource")
    @Primary
    DataSource mysql2pcDataSource(@Value("${spring.datasource.url}") String url,
                                  @Value("${spring.datasource.username}") String user,
                                  @Value("${spring.datasource.password}") String password) {
        MysqlXADataSource xa = new MysqlXADataSource();
        xa.setUrl(url);
        xa.setUser(user);
        xa.setPassword(password);
        AtomikosDataSourceBean dataSource = new AtomikosDataSourceBean();
        dataSource.setUniqueResourceName("mysql-follow-2pc");
        dataSource.setXaDataSource(xa);
        dataSource.setMaxPoolSize(10);
        return dataSource;
    }

    @Bean("postgres2pcDataSource")
    DataSource postgres2pcDataSource() {
        PGXADataSource xa = new PGXADataSource();
        xa.setServerNames(new String[]{System.getenv().getOrDefault("ZHIGUANG_2PC_PG_HOST", "127.0.0.1")});
        xa.setPortNumbers(new int[]{Integer.parseInt(System.getenv().getOrDefault("ZHIGUANG_2PC_PG_PORT", "5432"))});
        xa.setDatabaseName(System.getenv().getOrDefault("ZHIGUANG_2PC_PG_DATABASE", "zhiguang_2pc_test"));
        xa.setUser(System.getenv().getOrDefault("ZHIGUANG_2PC_PG_USER", "postgres"));
        xa.setPassword(System.getenv().getOrDefault("ZHIGUANG_2PC_PG_PASSWORD", ""));
        AtomikosDataSourceBean dataSource = new AtomikosDataSourceBean();
        dataSource.setUniqueResourceName("postgres-follow-2pc");
        dataSource.setXaDataSource(xa);
        dataSource.setMaxPoolSize(10);
        return dataSource;
    }

    @Bean("mysql2pcJdbcTemplate")
    JdbcTemplate mysql2pcJdbcTemplate(@Qualifier("mysql2pcDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean("postgres2pcJdbcTemplate")
    JdbcTemplate postgres2pcJdbcTemplate(@Qualifier("postgres2pcDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
