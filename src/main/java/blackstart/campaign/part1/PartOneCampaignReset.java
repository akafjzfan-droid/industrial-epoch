package blackstart.campaign.part1;

import arc.Core;
import arc.util.Log;
import mindustry.Vars;
import mindustry.core.GameState;
import mindustry.io.SaveIO;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Explicit native campaign-clear synchronization. Missing saves and ordinary world resets are not consent. */
public final class PartOneCampaignReset {
    private static Pending pending;
    private record Pending(Path dataReal,Path saveRoot,Path live,Path archive,Map<String,String> records,Map<Path,String> bases){}
    private PartOneCampaignReset(){}

    public static void onNativeClear(){
        if(Vars.headless||Core.app==null||pending!=null)return;
        boolean confirmedSettings=StackWalker.getInstance().walk(frames->frames.anyMatch(f->
                f.getClassName().equals("mindustry.ui.dialogs.SettingsMenuDialog")&&f.getMethodName().startsWith("lambda$new$")));
        if(!confirmedSettings)return;
        try{
            Pending prepared=prepare();if(prepared==null)return;
            pending=prepared;Core.app.post(()->finish(prepared));
        }catch(Exception error){failure(error);}
    }

    private static String hash(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
    private static BasicFileAttributes attributes(Path p)throws IOException{
        try{return Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}catch(NoSuchFileException absent){return null;}
    }
    private static void exactLocation(Path path,Path expectedReal)throws IOException{
        if(attributes(path)!=null&&!path.toRealPath().equals(expectedReal))throw new IOException("Redirected reset path");
    }
    private static Map<String,String> inventory(Path root)throws Exception{
        Map<String,String> out=new TreeMap<>();
        BasicFileAttributes first;
        try{first=Files.readAttributes(root,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}catch(NoSuchFileException absent){return out;}
        if(!first.isDirectory()||first.isSymbolicLink())throw new IOException("Campaign namespace is not a regular directory");
        Path real=root.toRealPath();
        try(var paths=Files.walk(root)){
            for(Path p:paths.sorted().toList()){
                var a=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                if(a.isSymbolicLink()||!p.toRealPath().startsWith(real))throw new IOException("Redirected campaign path");
                if(a.isDirectory())continue;
                if(!a.isRegularFile())throw new IOException("Unsupported campaign entry");
                out.put(root.relativize(p).toString().replace('\\','/'),hash(p));
            }
        }
        return out;
    }
    private static void copyVerified(Path source,Path target,String expected)throws Exception{
        Files.createDirectories(target.getParent());Files.copy(source,target);
        try(FileChannel channel=FileChannel.open(target,StandardOpenOption.WRITE)){channel.force(true);}
        if(!hash(source).equals(expected)||!hash(target).equals(expected))throw new IOException("Backup identity changed");
    }
    private static void writeStatus(Path archive,String phase)throws IOException{
        Path target=archive.resolve("status.txt");byte[] data=("schema=1\nphase="+phase+"\ntimeUTC="+Instant.now()+"\n").getBytes(StandardCharsets.UTF_8);
        try(FileChannel ch=FileChannel.open(target,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){
            ByteBuffer b=ByteBuffer.wrap(data);while(b.hasRemaining())ch.write(b);ch.force(true);
        }
    }
    private static Pending prepare()throws Exception{
        Path data=Vars.dataDirectory.file().toPath().toAbsolutePath().normalize();
        Path dataReal=data.toRealPath();Path saveRoot=Vars.saveDirectory.file().toPath().toAbsolutePath().normalize();
        exactLocation(saveRoot,dataReal.resolve("saves"));
        Path live=data.resolve("blackstart-early-campaign");exactLocation(live,dataReal.resolve("blackstart-early-campaign"));
        Map<String,String> records=inventory(live);
        Map<Path,String> bases=new LinkedHashMap<>();
        for(int i=0;i<3;i++){
            var primary=PartOneTravel.savedFile(i);
            addBase(bases,primary,saveRoot,dataReal);addBase(bases,SaveIO.backupFileFor(primary),saveRoot,dataReal);
        }
        // Native clearing deletes registered sector slots regardless of filename, not only canonical sector files.
        for(var sector:PartOneCampaign.planet.sectors)if(sector.save!=null){
            addBase(bases,sector.save.file,saveRoot,dataReal);addBase(bases,SaveIO.backupFileFor(sector.save.file),saveRoot,dataReal);
        }
        for(var slot:Vars.control.saves.getSaveSlots())if(slot.getSector()!=null&&slot.getSector().planet==PartOneCampaign.planet){
            addBase(bases,slot.file,saveRoot,dataReal);addBase(bases,SaveIO.backupFileFor(slot.file),saveRoot,dataReal);
        }
        if(records.isEmpty()&&bases.isEmpty()&&attributes(live)==null)return null;
        Path parent=data.resolve("blackstart-early-campaign-resets");exactLocation(parent,dataReal.resolve("blackstart-early-campaign-resets"));
        Files.createDirectories(parent);exactLocation(parent,dataReal.resolve("blackstart-early-campaign-resets"));
        Path archive=parent.resolve("reset-"+System.currentTimeMillis()+"-"+UUID.randomUUID());Files.createDirectory(archive);
        for(var e:records.entrySet())copyVerified(live.resolve(e.getKey()),archive.resolve("snapshot-records").resolve(e.getKey()),e.getValue());
        for(var e:bases.entrySet())copyVerified(e.getKey(),archive.resolve("bases").resolve(saveRoot.relativize(e.getKey())),e.getValue());
        var lines=new ArrayList<String>();lines.add("Native confirmed Ironwall campaign clear; research, stages, attempts and first-power restart.");
        for(var e:records.entrySet())lines.add(e.getValue()+"  snapshot-records/"+e.getKey());
        for(var e:bases.entrySet())lines.add(e.getValue()+"  bases/"+saveRoot.relativize(e.getKey()).toString().replace('\\','/'));
        Files.writeString(archive.resolve("SHA256.txt"),String.join("\n",lines)+"\n",StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
        writeStatus(archive,"prepared");return new Pending(dataReal,saveRoot,live,archive,records,bases);
    }
    private static void addBase(Map<Path,String> bases,arc.files.Fi file,Path saveRoot,Path dataReal)throws Exception{
        Path p=file.file().toPath().toAbsolutePath().normalize();
        if(p.equals(saveRoot)||!p.startsWith(saveRoot))throw new IOException("Unexpected native save directory");
        var attr=attributes(p);if(attr==null)return;
        if(!attr.isRegularFile()||attr.isSymbolicLink())throw new IOException("Unsupported native save");
        exactLocation(p,dataReal.resolve("saves").resolve(saveRoot.relativize(p)));
        String digest=hash(p),prior=bases.putIfAbsent(p,digest);
        if(prior!=null&&!prior.equals(digest))throw new IOException("Native save changed during snapshot");
    }
    private static void requireArchive(Pending p)throws IOException{
        var attr=attributes(p.archive);
        if(attr==null||!attr.isDirectory()||attr.isSymbolicLink())throw new IOException("Prepared archive directory is unavailable");
        exactLocation(p.archive,p.dataReal.resolve("blackstart-early-campaign-resets").resolve(p.archive.getFileName()));
    }
    private static void verifyArchive(Pending p)throws Exception{
        requireArchive(p);
        Path records=p.archive.resolve("snapshot-records");
        exactLocation(records,p.archive.toRealPath().resolve("snapshot-records"));
        if(!inventory(records).equals(p.records))throw new IOException("Campaign record archive changed");
        for(var e:p.bases.entrySet()){
            Path relative=p.saveRoot.relativize(e.getKey()),copy=p.archive.resolve("bases").resolve(relative);
            if(attributes(copy)==null)throw new IOException("Native save archive is missing");
            exactLocation(copy,p.archive.toRealPath().resolve("bases").resolve(relative));
            if(!hash(copy).equals(e.getValue()))throw new IOException("Native save archive changed");
        }
    }
    private static void finish(Pending p){
        boolean committed=false;
        try{
            if(pending!=p)return;
            if(!Vars.dataDirectory.file().toPath().toRealPath().equals(p.dataReal))throw new IOException("Game data directory changed");
            exactLocation(p.live,p.dataReal.resolve("blackstart-early-campaign"));
            exactLocation(p.saveRoot,p.dataReal.resolve("saves"));
            verifyArchive(p);
            if(!inventory(p.live).equals(p.records))throw new IOException("Campaign records changed during clear");
            // Native clear removes registered slots. Also retire only verified archived leftovers (e.g. an unregistered backup).
            for(int i=0;i<3;i++)for(var f:new arc.files.Fi[]{PartOneTravel.savedFile(i),SaveIO.backupFileFor(PartOneTravel.savedFile(i))}){
                Path file=f.file().toPath().toAbsolutePath().normalize();
                if(attributes(file)!=null&&!p.bases.containsKey(file))throw new IOException("Unarchived native save appeared during clear");
            }
            var remaining=new ArrayList<Path>();
            for(var e:p.bases.entrySet())if(attributes(e.getKey())!=null){
                exactLocation(e.getKey(),p.dataReal.resolve("saves").resolve(p.saveRoot.relativize(e.getKey())));
                if(!hash(e.getKey()).equals(e.getValue()))throw new IOException("Native save changed during clear");
                if(!hash(p.archive.resolve("bases").resolve(p.saveRoot.relativize(e.getKey()))).equals(e.getValue()))throw new IOException("Native save archive mismatch");
                remaining.add(e.getKey());
            }
            for(Path path:remaining)Files.delete(path);
            if(attributes(p.live)!=null)Files.move(p.live,p.archive.resolve("retired-live"),StandardCopyOption.ATOMIC_MOVE);
            committed=true;
            PartOneTravel.loaded();PartOnePolicy.restore();
            if(Vars.state!=null&&Vars.state.isGame()&&PartOneState.mode()){
                Vars.control.saves.resetSave();Vars.logic.reset();Vars.state.set(GameState.State.menu);
            }
            PartOneCampaign.syncUnlocks();
            if(Vars.ui!=null){Vars.ui.research.rebuildItems();if(Vars.ui.planet.isShown()&&Vars.ui.planet.selected!=null)Vars.ui.planet.selectSector(Vars.ui.planet.selected);}
            writeStatus(p.archive,"complete");
            if(Vars.ui!=null)Vars.ui.showInfoToast(PartOneUi.tr("reset-complete"),5f);
        }catch(Exception error){
            Log.err(error);
            try{requireArchive(p);writeStatus(p.archive,committed?"reset-complete-status-warning":"failed-preserved");}catch(Exception statusError){Log.err(statusError);}
            if(Vars.ui!=null)Vars.ui.showInfo(PartOneUi.tr(committed?"reset-status-warning":"reset-failed"));
        }finally{if(pending==p)pending=null;}
    }
    private static void failure(Exception error){
        Log.err(error);
        if(Core.app!=null)Core.app.post(()->{if(Vars.ui!=null)Vars.ui.showInfo(PartOneUi.tr("reset-failed"));});
    }
}
