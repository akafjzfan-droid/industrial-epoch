package blackstart.industry;

import arc.files.Fi;
import java.io.*;
import java.nio.file.*;

/** Exports the packaged, offline-generated map without touching the currently running world. */
public final class IndustrialDemo {
    public static void writeMap(Fi output){
        Path target=output.file().toPath().toAbsolutePath();
        if(Files.exists(target))throw new IllegalArgumentException("Refuse overwriting map: "+target);
        try(var stream=IndustrialDemo.class.getResourceAsStream("/maps/industry-foundry.msav")){
            if(stream==null)throw new IllegalStateException("Packaged industrial map missing");
            Files.createDirectories(target.getParent());
            try(var destination=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW)){stream.transferTo(destination);}
        }catch(IOException failure){throw new IllegalStateException("Industrial map export failed: "+target,failure);}
    }
    private IndustrialDemo(){}
}
