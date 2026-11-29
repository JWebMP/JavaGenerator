module com.jwebmp.java.generator.test {
    requires com.jwebmp.java.generator;
    requires org.junit.jupiter.api;
    requires java.compiler;
    requires java.sql;
    requires com.jwebmp.webawesome;
    requires com.jwebmp.core.angular;

    uses com.jwebmp.java.generator.client.JavaSourceExporter;

    provides com.jwebmp.java.generator.client.spi.JavaTypeAdapter with
            com.jwebmp.java.generator.test.JavaGeneratorTest.ConstructorAdapter;

    exports com.jwebmp.java.generator.test;

    opens com.jwebmp.java.generator.test to
            org.junit.platform.commons,
            tools.jackson.databind;
}
