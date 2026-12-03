package com.valkyria.worlds;

import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.channels.*;
import java.security.MessageDigest;
import java.util.*;
import java.io.*;
import java.util.stream.Stream;

/** Runs with the server fully stopped, under the same exclusive launcher lock. */
public final class OfflineWorlds {
 private final Path root,home,templates,journal;
 private static final Set<String> OMIT=Set.of("session.lock","playerdata","stats","advancements","players","paper-world.yml");
 private OfflineWorlds(Path root)throws IOException{
  this.root=root.toRealPath();
  home=this.root.resolve("plugins/ValkyriaWorlds");
  templates=home.resolve("templates");journal=home.resolve("restore.properties");
  safe(home);safe(templates);Files.createDirectories(templates);
 }
 private static void name(String n){if(!n.matches("[A-Za-z0-9_-]{1,64}")||Set.of("plugins","logs","config","libraries","versions","cache","backups").contains(n.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Invalid or protected name: "+n);}
 private void safe(Path p)throws IOException{
  if(!p.normalize().startsWith(root))throw new IOException("Path outside server");
  Path q=root;for(Path part:root.relativize(p.normalize())){q=q.resolve(part);if(Files.isSymbolicLink(q))throw new IOException("Symbolic link rejected: "+q);}
 }
 private Path live(String n)throws IOException{name(n);Path p=root.resolve(n);safe(p);return p;}
 private Path template(String n)throws IOException{name(n);Path p=templates.resolve(n);safe(p);return p;}
 private static void copy(Path from,Path to)throws IOException{
  if(Files.isSymbolicLink(from)||!Files.isDirectory(from,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a world directory: "+from);
  Files.walkFileTree(from,new SimpleFileVisitor<Path>(){
   @Override public FileVisitResult preVisitDirectory(Path d,BasicFileAttributes a)throws IOException{
    if(!d.equals(from)&&OMIT.contains(d.getFileName().toString()))return FileVisitResult.SKIP_SUBTREE;
    Files.createDirectory(to.resolve(from.relativize(d)));return FileVisitResult.CONTINUE;
   }
   @Override public FileVisitResult visitFile(Path f,BasicFileAttributes a)throws IOException{
    if(!a.isRegularFile()||Files.isSymbolicLink(f))throw new IOException("Unsupported file: "+f);
    if(!OMIT.contains(f.getFileName().toString()))Files.copy(f,to.resolve(from.relativize(f)),StandardCopyOption.COPY_ATTRIBUTES);
    return FileVisitResult.CONTINUE;
   }
  });
 }
 private static void preservePlayerRecords(Path old,Path stage)throws IOException{
  // Copy current permanent player records, never the captured versions.
  Files.walkFileTree(old,new SimpleFileVisitor<Path>(){
   @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes a)throws IOException{
    if(Files.isSymbolicLink(dir))throw new IOException("Symlink rejected: "+dir);
    Path relative=old.relativize(dir);
    if(!dir.equals(old)&&Set.of("playerdata","stats","advancements","players").contains(dir.getFileName().toString())){
     Path destination=stage.resolve(relative);
     Files.createDirectories(destination.getParent());
     Files.walkFileTree(dir,new SimpleFileVisitor<Path>(){
      @Override public FileVisitResult preVisitDirectory(Path d,BasicFileAttributes attrs)throws IOException{
       if(Files.isSymbolicLink(d))throw new IOException("Symlink rejected: "+d);
       Files.createDirectory(destination.resolve(dir.relativize(d)));return FileVisitResult.CONTINUE;
      }
      @Override public FileVisitResult visitFile(Path f,BasicFileAttributes attrs)throws IOException{
       if(!attrs.isRegularFile()||Files.isSymbolicLink(f))throw new IOException("Unsupported player record: "+f);
       Files.copy(f,destination.resolve(dir.relativize(f)),StandardCopyOption.COPY_ATTRIBUTES);return FileVisitResult.CONTINUE;
      }
     });
     return FileVisitResult.SKIP_SUBTREE;
    }
    return FileVisitResult.CONTINUE;
   }
   @Override public FileVisitResult visitFile(Path f,BasicFileAttributes a)throws IOException{
    if(Files.isSymbolicLink(f))throw new IOException("Symlink rejected: "+f);
    if(f.getFileName().toString().equals("paper-world.yml")||f.getFileName().toString().equals("uid.dat")){
     Path dest=stage.resolve(old.relativize(f));Files.createDirectories(dest.getParent());
     Files.copy(f,dest,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.COPY_ATTRIBUTES);
    }
    return FileVisitResult.CONTINUE;
   }
  });
 }
 private static String digest(Path p)throws Exception{
  MessageDigest d=MessageDigest.getInstance("SHA-256");
  try(Stream<Path> walk=Files.walk(p)){
   for(Path f:walk.sorted().toList()){
    if(Files.isSymbolicLink(f))throw new IOException("Symlink: "+f);
    if(Files.isDirectory(f))continue;
    if(!Files.isRegularFile(f))throw new IOException("Unsupported file: "+f);
    d.update(p.relativize(f).toString().replace(File.separatorChar,'/').getBytes(java.nio.charset.StandardCharsets.UTF_8));d.update((byte)0);
    MessageDigest fd=MessageDigest.getInstance("SHA-256");
    try(InputStream in=Files.newInputStream(f)){byte[] buf=new byte[1048576];int n;while((n=in.read(buf))!=-1)fd.update(buf,0,n);}
    d.update(fd.digest());
   }
  }return HexFormat.of().formatHex(d.digest());
 }
 static void checkNested(Path p)throws IOException{
  Path dims=p.resolve("dimensions");
  if(!Files.exists(dims,LinkOption.NOFOLLOW_LINKS))return;
  if(Files.isSymbolicLink(dims)||!Files.isDirectory(dims))throw new IOException("Invalid dimensions directory: "+dims);
  try(var ns=Files.list(dims)){if(!ns.map(x->x.getFileName().toString()).collect(java.util.stream.Collectors.toSet()).equals(Set.of("minecraft")))throw new IOException("Custom dimensions are not supported in a seasonal level: "+p);}
  Path vanilla=dims.resolve("minecraft");
  if(Files.isSymbolicLink(vanilla)||!Files.isDirectory(vanilla))throw new IOException("Invalid minecraft dimensions: "+vanilla);
  try(var ds=Files.list(vanilla)){if(!ds.map(x->x.getFileName().toString()).collect(java.util.stream.Collectors.toSet()).equals(Set.of("overworld","the_nether","the_end")))throw new IOException("Expected exactly three vanilla dimensions: "+p);}
  for(String dim:List.of("overworld","the_nether","the_end"))if(!Files.isDirectory(vanilla.resolve(dim),LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid dimension: "+dim);
 }
 private static void world(Path p)throws IOException{
  checkNested(p);
  if(!Files.isRegularFile(p.resolve("level.dat"),LinkOption.NOFOLLOW_LINKS))throw new IOException("Missing level.dat: "+p);
 }
 static void store(Path p,Properties v)throws IOException{
  Path t=Files.createTempFile(p.getParent(),".journal-",".tmp");
  try{try(FileOutputStream out=new FileOutputStream(t.toFile())){v.store(out,null);out.getFD().sync();}Files.move(t,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(t);}
 }
 private static Properties read(Path p)throws IOException{
  if(Files.isSymbolicLink(p))throw new IOException("Symlink rejected");
  Properties v=new Properties();try(InputStream in=Files.newInputStream(p)){v.load(in);}return v;
 }
 private List<String> configured()throws IOException{
  // A plain-text allowlist exported by the plugin, never arbitrary CLI paths.
  Path p=home.resolve("world-targets.txt");safe(p);
  List<String> out=Files.readAllLines(p).stream().map(String::trim).filter(s->!s.isEmpty()).toList();
  if(out.isEmpty()||new HashSet<>(out).size()!=out.size())throw new IOException("Empty or duplicate allowlist");
  for(String n:out)live(n);return out;
 }
 private void capture(String id)throws Exception{
  Path dst=template(id);if(Files.exists(dst))throw new IOException("Template already exists; immutable");
  Path stage=Files.createTempDirectory(templates,".capture-");
  Properties manifest=new Properties();
  for(String n:configured()){
   Path src=live(n);world(src);Path p=stage.resolve(n);copy(src,p);world(p);manifest.setProperty(n,digest(p));
  }
  store(stage.resolve("manifest.properties"),manifest);Files.move(stage,dst,StandardCopyOption.ATOMIC_MOVE);
  System.out.println("Captured "+id+"; existing templates unchanged.");
 }
 private Properties verify(String id)throws Exception{
  Path p=template(id);Properties m=read(p.resolve("manifest.properties"));
  if(!m.stringPropertyNames().equals(new HashSet<>(configured())))throw new IOException("Template target set differs from allowlist");
  for(String n:m.stringPropertyNames()){Path src=p.resolve(n);safe(src);world(src);if(!digest(src).equals(m.getProperty(n)))throw new IOException("Template digest mismatch: "+n);}
  return m;
 }
 private void restore(String id)throws Exception{
  if(Files.exists(journal))throw new IOException("Restore journal exists. Resolve previous operation before retry.");
  Properties m=verify(id);List<String> names=configured();
  String op=UUID.randomUUID().toString();
  Properties j=new Properties();j.setProperty("template",id);j.setProperty("operation",op);j.setProperty("worlds",String.join(",",names));j.setProperty("phase","STAGING");
  store(journal,j);
  for(String n:names){
   Path old=live(n);world(old);
   Path stage=root.resolve(".valkyria-"+op+"-"+n+"-new");safe(stage);
   Path source=template(id).resolve(n);
   if(Files.isDirectory(old.resolve("dimensions"))!=Files.isDirectory(source.resolve("dimensions")))throw new IOException("Template and live world storage layouts differ: "+n);
   copy(source,stage);
   if(!digest(stage).equals(m.getProperty(n)))throw new IOException("Staging verification failed: "+n);
   // Preserve the existing world identity, not a template's identity from a different server.
   Path uid=old.resolve("uid.dat");
   if(Files.exists(uid,LinkOption.NOFOLLOW_LINKS)){
    if(!Files.isRegularFile(uid,LinkOption.NOFOLLOW_LINKS)||Files.size(uid)!=16)throw new IOException("Invalid world UUID: "+n);
    Files.copy(uid,stage.resolve("uid.dat"),StandardCopyOption.REPLACE_EXISTING);
   }
   preservePlayerRecords(old,stage);
   j.setProperty("digest."+n,digest(stage));
  }
  j.setProperty("phase","SWAPPING");store(journal,j);
  for(String n:names){
   Path old=live(n),stage=root.resolve(".valkyria-"+op+"-"+n+"-new"),retired=root.resolve(".valkyria-"+op+"-"+n+"-old");
   safe(stage);safe(retired);Files.move(old,retired,StandardCopyOption.ATOMIC_MOVE);
   Files.move(stage,old,StandardCopyOption.ATOMIC_MOVE);
   j.setProperty("installed."+n,"true");store(journal,j);
  }
  j.setProperty("phase","COMPLETE");store(journal,j);
  System.out.println("Restored "+id+". Retired worlds retained until operator verification. Journal: "+journal);
 }
 private void rollback()throws Exception{
  Properties j=read(journal);String op=j.getProperty("operation");UUID.fromString(op);
  List<String> names=Arrays.asList(j.getProperty("worlds").split(","));
  if(!new HashSet<>(configured()).equals(new HashSet<>(names)))throw new IOException("Target set changed");
  for(String n:names){
   Path old=live(n),retired=root.resolve(".valkyria-"+op+"-"+n+"-old"),stage=root.resolve(".valkyria-"+op+"-"+n+"-new");
   safe(retired);safe(stage);
   if(Files.exists(retired)){
    if(Files.exists(old)){
     Path rejected=root.resolve(".valkyria-"+op+"-"+n+"-rejected");safe(rejected);
     Files.move(old,rejected,StandardCopyOption.ATOMIC_MOVE);
    }
    Files.move(retired,old,StandardCopyOption.ATOMIC_MOVE);
   }
   world(old);
  }
  Files.move(journal,home.resolve("restore-"+op+"-rolled-back.properties"),StandardCopyOption.ATOMIC_MOVE);
  System.out.println("Original live worlds restored; staging directories retained.");
 }
 private void finish()throws Exception{
  Properties j=read(journal);if(!"COMPLETE".equals(j.getProperty("phase")))throw new IOException("Restore incomplete; rollback required");
  String op=j.getProperty("operation");UUID.fromString(op);
  for(String n:configured())world(live(n));
  Files.move(journal,home.resolve("restore-"+op+"-complete.properties"),StandardCopyOption.ATOMIC_MOVE);
  System.out.println("Restore acknowledged. Retired directories may be removed manually after validation.");
 }
 public static void main(String[] args)throws Exception{
  if(args.length<2)throw new IllegalArgumentException("Usage: java -jar ValkyriaWorlds.jar <server-root> capture|verify|restore|rollback|finish [template]");
  OfflineWorlds w=new OfflineWorlds(Path.of(args[0]));
  // Advisory lock is shared with the supplied launcher. Never use an unguarded server launch.
  Path lock=w.home.resolve("server-operation.lock");w.safe(lock);
  try(FileChannel ch=FileChannel.open(lock,StandardOpenOption.CREATE,StandardOpenOption.WRITE);FileLock held=ch.tryLock()){
   if(held==null)throw new IOException("Server or another operation holds launcher lock");
   switch(args[1]){
    case "launch" -> {
      if(Files.exists(w.journal)||Files.exists(w.home.resolve("season-request.properties"))||Files.exists(w.home.resolve("reset-request.txt")))throw new IOException("World restore pending; launch blocked");
      if(args.length<3)throw new IllegalArgumentException("Paper JAR required");
      List<String> cmd=new ArrayList<>();cmd.add(Path.of(System.getProperty("java.home"),"bin","java").toString());cmd.add("-jar");cmd.add(args[2]);cmd.addAll(Arrays.asList(args).subList(3,args.length));
      Process child=new ProcessBuilder(cmd).directory(w.root.toFile()).inheritIO().start();
      Thread hook=new Thread(()->{child.destroy();try{child.waitFor();}catch(InterruptedException e){Thread.currentThread().interrupt();}});Runtime.getRuntime().addShutdownHook(hook);
      int exit=child.waitFor();Runtime.getRuntime().removeShutdownHook(hook);if(exit!=0)throw new IOException("Paper exited "+exit);
    }
    case "capture" -> {if(args.length!=3)throw new IllegalArgumentException("Template required");w.capture(args[2]);}
    case "verify" -> {if(args.length!=3)throw new IllegalArgumentException("Template required");w.verify(args[2]);System.out.println("Verified "+args[2]);}
    case "restore" -> {if(args.length!=3)throw new IllegalArgumentException("Template required");w.restore(args[2]);}
    case "season-restore" -> {
      Path request=w.home.resolve("season-request.properties");Properties req=read(request);
      String season=req.getProperty("season",""),id=req.getProperty("template","");
      if(!season.matches("[A-Za-z0-9_-]{1,48}")||!new HashSet<>(w.configured()).equals(new HashSet<>(Arrays.asList(req.getProperty("worlds","").split(",")))))throw new IOException("Invalid season request");
      if(!Files.exists(w.journal))w.restore(id);
      Properties j=read(w.journal);
      if(!"COMPLETE".equals(j.getProperty("phase"))||!id.equals(j.getProperty("template")))throw new IOException("Incomplete or mismatched restoration");
      for(String n:w.configured()){
       Path old=w.live(n);world(old);
       String expected=j.getProperty("digest."+n);
       if(expected==null||!expected.equals(digest(old)))throw new IOException("Restored world verification failed: "+n);
      }
      req.setProperty("operation",j.getProperty("operation"));store(w.home.resolve("season-receipt.properties"),req);
      w.finish();Files.delete(request);
    }
    case "rollback" -> w.rollback();
    case "finish" -> w.finish();
    default -> throw new IllegalArgumentException("Unknown operation");
   }
  }
 }
}
