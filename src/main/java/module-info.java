module com.jwebmp.java.generator {
    requires transitive com.jwebmp.java.generator.client;
    requires transitive com.jwebmp.core;
    requires java.compiler;
    requires org.apache.logging.log4j;

    exports com.jwebmp.java.generator;

    opens com.jwebmp.java.generator to
            tools.jackson.databind;

    uses com.jwebmp.java.generator.client.spi.JavaTypeAdapter;

    provides com.jwebmp.java.generator.client.JavaSourceExporter with
            com.jwebmp.java.generator.JavaGenerator;
}
