package com.jwebmp.java.generator;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.utils.LogUtils;
import org.apache.logging.log4j.Level;
import java.nio.file.Path;

/** CLI: [--component-json] input.json package.name ClassName output-source-root. */
public final class JavaGeneratorBootstrap {
    private JavaGeneratorBootstrap() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 5 && args[0].equals("--component-json")) {
            var result = new JavaGenerator()
                    .export(
                            JavaComponentIO.read(Path.of(args[1])),
                            com.jwebmp.java.generator.client.JavaExportOptions.defaults(args[2], args[3]));
            JavaExportFiles.write(result, Path.of(args[4]));
            return;
        }
        if (args.length == 4) {
            var result = new JavaGenerator()
                    .generate(
                            JavaDesignIO.read(Path.of(args[0])),
                            com.jwebmp.java.generator.client.JavaExportOptions.defaults(args[1], args[2]));
            JavaExportFiles.write(result, Path.of(args[3]));
            return;
        }
        if (args.length != 0)
            throw new IllegalArgumentException(
                    "Usage: [--component-json] input.json package.name ClassName output-source-root");
        LogUtils.addHighlightedConsoleLogger(Level.DEBUG);
        IGuiceContext.registerModule("com.jwebmp.java.generator");
        IGuiceContext.instance().inject();
    }
}
