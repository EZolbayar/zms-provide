package com.example.terguun.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * ZMS нь Banker-ийн анхны хүснэгтүүдийг зөвхөн уншина. schema.sql-ийн үүсгэдэг ZMS-ийн өөрийн
 * хүснэгтүүдээс бусад бүх entity @Immutable байх ёстой. Шинэ entity нэмэхэд мартвал энэ тест унана.
 */
class BankerTablesReadOnlyTest {

    /** schema.sql-ийн үүсгэдэг, ZMS-ийн бичдэг хүснэгтүүд. */
    private static final Set<String> ZMS_TABLES = Set.of("TBCUSTOMERS", "TBSAINUPLOADLOG", "ADDRESS_MAPPING");

    @Test
    void everyBankerEntityIsImmutable() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        List<Class<?>> entities = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.example.terguun")) {
            entities.add(Class.forName(definition.getBeanClassName()));
        }

        List<String> tables = entities.stream().map(BankerTablesReadOnlyTest::table).toList();
        assertThat(tables).containsAll(ZMS_TABLES).contains("TBUSERS", "TBACCOUNTS", "TBCLIENTS");

        List<String> writableBankerTables = entities.stream()
                .filter(type -> !ZMS_TABLES.contains(table(type)))
                .filter(type -> !type.isAnnotationPresent(Immutable.class))
                .map(BankerTablesReadOnlyTest::table)
                .toList();
        assertThat(writableBankerTables).isEmpty();
    }

    private static String table(Class<?> type) {
        Table table = type.getAnnotation(Table.class);
        return table == null ? type.getSimpleName() : table.name();
    }
}
