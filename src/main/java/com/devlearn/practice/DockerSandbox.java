package com.devlearn.practice;

import java.util.*;
import java.util.stream.Collectors;

/** Small offline engine: commands operate on a candidate snapshot, never a Docker socket. */
public final class DockerSandbox {
    public static final String DOCKERFILE = """
            FROM nginx:alpine
            COPY index.html /usr/share/nginx/html/index.html
            EXPOSE 80
            """;
    public static final String COMPOSE = """
            name: demo
            services:
              web:
                image: nginx:alpine
                ports: ["8080:80"]
                depends_on: [cache]
              cache:
                image: redis:alpine
                command: ["redis-server", "--appendonly", "yes"]
                volumes: ["data:/data"]
            volumes:
              data: {}
            """;
    private static final String WEB="nginx:alpine", CACHE="redis:alpine";
    private static final String FRONT="demo-web-1", BACK="demo-cache-1", NET="demo_default", DATA="demo_data";
    public enum Mode {
        FREE("Sandbox","Explore the local image catalog. Start a web container and inspect its published port.",
                "docker images\ndocker run -d --name web -p 8080:80 nginx:alpine\ndocker ps"),
        START("1 · Lifecycle","The web container is stopped. Start the original container, keeping its image and port mapping.",
                "docker ps -a\ndocker logs web\ndocker start web"),
        PORT("2 · Port conflict","Free host port 8080 by stopping old. Keep old for inspection and publish nginx:alpine as web on 8080:80.",
                "docker ps\ndocker stop old\ndocker run -d --name web -p 8080:80 nginx:alpine"),
        BUILD("3 · Image layers","Change index.html to Hello. Build site:v1 and run it as site on 8081:80.",
                "edit index.html Hello\ndocker build -t site:v1 .\ndocker run -d --name site -p 8081:80 site:v1"),
        NETWORK("4 · Networking","Connect running web and cache to a shared user-defined network. Keep cache private. Use probe to check port 6379.",
                "docker network create app\ndocker network connect app web\ndocker network connect app cache\nprobe web cache:6379"),
        STORAGE("5 · Persistence","Replace cache with a new redis:alpine container named cache. Remount store at /data and retain the original note.",
                "read cache\ndocker stop cache\ndocker rm cache\ndocker run -d --name cache -v store:/data redis:alpine\nread cache"),
        LIMITS("6 · Resources","Run nginx:alpine as web with a memory limit of 128 MiB and half a CPU.",
                "docker run -d --name web --memory 128m --cpus 0.5 nginx:alpine\ndocker stats --no-stream"),
        STACK("7 · Compose","Launch the demo Compose project. Both services must run with the published web port, private cache and named volume.",
                "docker compose config\ndocker compose up -d\ndocker compose ps\nprobe demo-web-1 cache:6379"),
        INCIDENT("8 · Recovery","The demo stack is down and a legacy server owns 8080. Restore both services, remove legacy and preserve the demo volume note.",
                "docker ps -a\ndocker stop legacy\ndocker rm legacy\ndocker compose up -d\ndocker compose logs\nread demo-cache-1");

        private final String title;
        public final String goal, guide;
        Mode(String title,String goal,String guide) { this.title=title; this.goal=goal; this.guide=guide; }
        @Override public String toString() { return title; }
    }
    public record Image(String base,String page,boolean built) {
        public int port() { return base.equals(WEB) ? 80 : 6379; }
        public String layers() {
            return "Base: "+base+"\n  Alpine filesystem\n  "+(port()==80?"nginx server":"Redis server")
                    +(built ? "\n  COPY index.html → "+page+"\nMetadata: EXPOSE 80 (not published)" : "");
        }
    }
    public record Container(int id,String tag,Image image,String status,int host,int target,String volume,
                            Set<String> networks,int memory,double cpus,boolean compose,int starts,List<String> logs) {
        public Container { networks=Set.copyOf(networks); logs=List.copyOf(logs); }
        public boolean running() { return status.equals("running"); }
        public String ports() { return host==0 ? "private" : host+" → "+target+(running()?"":" (idle)"); }
        public String limits() {
            return (memory==0?"no RAM limit":memory+" MiB")+" · "+(cpus==0?"no CPU limit":cpus+" CPU");
        }
        public String describe() {
            return "Container #"+id+" · "+status+" · Starts: "+starts+"\nImage: "+tag+"\nTCP: "+ports()
                    +"\nNetworks: "+String.join(", ",new TreeSet<>(networks))
                    +"\nStorage: "+(volume.isEmpty()?"writable container layer":volume+" → /data")
                    +"\nLimits: "+limits()+"\n"+image.layers()+"\n\nLogs\n"+String.join("\n",logs);
        }
        Container change(String next,Set<String> links,String event) {
            var events=new ArrayList<>(logs);
            events.add(event);
            if (events.size()>20) events.removeFirst();
            return new Container(id,tag,image,next,host,target,volume,links,memory,cpus,compose,starts,events);
        }
        Container started() {
            var next=change("running",networks,"Start "+(starts+1)+" · Listening on "+image.port());
            return new Container(id,tag,image,next.status(),host,target,volume,networks,memory,cpus,compose,starts+1,next.logs());
        }
    }
    public record State(Map<String,Image> images,Map<String,Container> containers,Set<String> networks,
                        Map<String,String> volumes,Map<String,String> writable,String page,int nextId) {
        public State {
            images=Collections.unmodifiableMap(new TreeMap<>(images));
            containers=Collections.unmodifiableMap(new TreeMap<>(containers));
            networks=Collections.unmodifiableSet(new TreeSet<>(networks));
            volumes=Collections.unmodifiableMap(new TreeMap<>(volumes));
            writable=Map.copyOf(writable);
        }
    }

    private final Mode mode;
    private State state;
    private final Deque<State> undo=new ArrayDeque<>();
    public DockerSandbox(Mode mode) { this.mode=mode; reset(); }
    public State state() { return state; }
    public boolean canUndo() { return !undo.isEmpty(); }
    public void reset() {
        var engine=new Engine(new State(Map.of(WEB,new Image(WEB,"Welcome",false),CACHE,new Image(CACHE,"",false)),
                Map.of(),Set.of("bridge"),Map.of(),Map.of(),"Welcome",1));
        switch (mode) {
            case START -> {
                engine.launch("web",WEB,8080,80,"","bridge",0,0,false,true);
                engine.lifecycle("stop","web");
            }
            case PORT -> engine.launch("old",WEB,8080,80,"","bridge",0,0,false,true);
            case NETWORK -> {
                engine.launch("web",WEB,0,0,"","bridge",0,0,false,true);
                engine.launch("cache",CACHE,0,0,"","bridge",0,0,false,true);
            }
            case STORAGE -> {
                engine.launch("cache",CACHE,0,0,"store","bridge",0,0,false,true);
                engine.volumes.put("store","keep me");
            }
            case INCIDENT -> {
                engine.compose(List.of("up","-d"));
                engine.volumes.put(DATA,"orders");
                engine.compose(List.of("down"));
                engine.launch("legacy",WEB,8080,80,"","bridge",0,0,false,true);
            }
            default -> {}
        }
        state=engine.snapshot();
        undo.clear();
    }
    private boolean running(String name,String base,int host) {
        var c=state.containers().get(name);
        return c!=null && c.running() && c.image().base().equals(base) && c.host()==host
                && (host==0 || c.target()==c.image().port());
    }
    private static boolean linked(Container first,Container second) {
        return first.networks().stream().anyMatch(n -> !n.equals("bridge") && second.networks().contains(n));
    }
    public boolean solved() {
        var all=state.containers();
        var web=all.get("web");
        var cache=all.get("cache");
        return switch (mode) {
            case FREE -> false;
            case START -> running("web",WEB,8080) && web.id()==1;
            case PORT -> running("web",WEB,8080) && all.containsKey("old") && all.get("old").id()==1 && !all.get("old").running();
            case BUILD -> running("site",WEB,8081) && all.get("site").tag().equals("site:v1")
                    && all.get("site").image().equals(new Image(WEB,"Hello",true))
                    && all.get("site").image().equals(state.images().get("site:v1"));
            case NETWORK -> web!=null && web.running() && web.image().base().equals(WEB) && running("cache",CACHE,0) && linked(web,cache);
            case STORAGE -> running("cache",CACHE,0) && cache.id()!=1 && cache.volume().equals("store")
                    && "keep me".equals(state.volumes().get("store"));
            case LIMITS -> web!=null && web.running() && web.tag().equals(WEB) && web.memory()==128 && web.cpus()==0.5;
            case STACK, INCIDENT -> running(FRONT,WEB,8080) && running(BACK,CACHE,0)
                    && all.get(FRONT).compose() && all.get(BACK).compose()
                    && all.get(FRONT).networks().contains(NET) && all.get(BACK).networks().contains(NET)
                    && all.get(BACK).volume().equals(DATA)
                    && (mode==Mode.STACK || !all.containsKey("legacy") && "orders".equals(state.volumes().get(DATA)));
        };
    }
    public String run(String command) {
        try {
            require(command.length()<=300,"Use at most 300 characters.");
            if (command.strip().equals("undo")) {
                require(canUndo(),"Nothing to undo.");
                state=undo.pop();
                return "Restored the previous engine state.";
            }
            var engine=new Engine(state);
            String reply=engine.execute(Command.parseDocker(command));
            var next=engine.snapshot();
            if (!next.equals(state)) {
                undo.push(state);
                if (undo.size()>50) undo.removeLast();
                state=next;
            }
            return reply;
        } catch (IllegalArgumentException bad) { return "Error: "+bad.getMessage(); }
    }
    private static void require(boolean ok,String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
    private static String name(String value) {
        require(value.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,31}"),"Use a short resource name.");
        return value;
    }
    private static int port(String value) {
        require(value.matches("[0-9]{1,5}"),"Use a numeric port.");
        int number=Integer.parseInt(value);
        require(number>=1 && number<=65535,"Port must be between 1 and 65535.");
        return number;
    }

    private static final class Engine {
        final Map<String,Image> images;
        final Map<String,Container> containers;
        final Set<String> networks;
        final Map<String,String> volumes,writable;
        String page;
        int nextId;
        Engine(State s) {
            images=new TreeMap<>(s.images()); containers=new TreeMap<>(s.containers());
            networks=new TreeSet<>(s.networks()); volumes=new TreeMap<>(s.volumes());
            writable=new TreeMap<>(s.writable()); page=s.page(); nextId=s.nextId();
        }
        State snapshot() { return new State(images,containers,networks,volumes,writable,page,nextId); }
        Container get(String key) {
            var c=containers.get(key);
            require(c!=null,"Unknown container: "+key);
            return c;
        }
        String execute(Command cmd) {
            var args=cmd.args();
            if (cmd.name().equals("edit") && args.size()==2 && args.getFirst().equals("index.html")) {
                page=args.getLast();
                return "Build context changed. Rebuild to copy the new page.";
            }
            if (cmd.name().equals("probe") && args.size()==2) {
                var source=get(args.getFirst());
                var pair=args.getLast().split(":",-1);
                require(pair.length==2,"Use probe source destination:port");
                String dest=source.compose() && pair[0].equals("cache") ? BACK : pair[0];
                var target=get(dest);
                require(source.running() && target.running() && linked(source,target),"Name unreachable. Start both containers on a shared custom network.");
                require(port(pair[1])==target.image().port(),"No listener at that container port.");
                return "Connected to "+dest+" on "+pair[1];
            }
            boolean write=cmd.name().equals("write");
            if ((write || cmd.name().equals("read")) && args.size()==(write?2:1)) {
                String key=args.getFirst();
                var c=get(key);
                require(c.running(),"Start the container first.");
                var storage=c.volume().isEmpty()?writable:volumes;
                String slot=c.volume().isEmpty()?key:c.volume();
                if (write) storage.put(slot,args.getLast());
                return "/data/note: "+storage.getOrDefault(slot,"");
            }
            require(cmd.name().equals("docker") && !args.isEmpty(),"See Commands for simulated syntax.");
            String op=args.getFirst(), last=args.getLast();
            var a=args.subList(1,args.size());
            int n=a.size();
            switch (op) {
                case "images" -> { if (n==0) return String.join("\n",images.keySet()); }
                case "build" -> {
                    if (n!=3 || !a.getFirst().equals("-t") || !last.equals(".")) break;
                    String tag=a.get(1);
                    require(tag.matches("[a-z0-9][a-z0-9._-]{0,23}(:[a-zA-Z0-9._-]{1,16})?") && !Set.of(WEB,CACHE).contains(tag),"Use a local tag such as site:v1.");
                    require(images.size()<24 || images.containsKey(tag),"Image limit reached.");
                    var image=new Image(WEB,page,true);
                    images.put(tag,image);
                    return "Built "+tag+"\n"+image.layers();
                }
                case "run","create" -> { return parseRun(a,op.equals("run")); }
                case "start","stop","restart","rm" -> { if (n==1) return lifecycle(op,last); }
                case "inspect" -> { if (n==1) return get(last).describe(); }
                case "logs" -> { if (n==1) return String.join("\n",get(last).logs()); }
                case "port" -> { if (n==1) return get(last).ports(); }
                case "ps" -> { if (n==0 || a.equals(List.of("-a"))) return list(n==1,false); }
                case "stats" -> { if (n==0 || a.equals(List.of("--no-stream"))) return list(false,false); }
                case "compose" -> { return compose(a); }
                case "network","volume" -> { return resource(op,a); }
            }
            throw new IllegalArgumentException("Unsupported Docker command. Press F1 for examples.");
        }
        String list(boolean all,boolean compose) {
            return containers.entrySet().stream().filter(e -> (all || e.getValue().running()) && (!compose || e.getValue().compose()))
                    .map(e -> e.getKey()+" · "+e.getValue().tag()+" · "+e.getValue().status()+" · "+e.getValue().ports()+" · "+e.getValue().limits())
                    .collect(Collectors.joining("\n"));
        }
        String parseRun(List<String> a,boolean start) {
            require(!a.isEmpty(),"Supply an image.");
            String key="box"+nextId,network="bridge",volume="";
            int host=0,target=0,memory=0;
            double cpus=0;
            var seen=new HashSet<String>();
            for (int i=0;i<a.size()-1;i++) {
                String flag=a.get(i);
                require(seen.add(flag),"Duplicate option: "+flag);
                if (flag.equals("-d") && start) continue;
                require(++i<a.size()-1,"Missing option value or image.");
                String value=a.get(i);
                switch (flag) {
                    case "--name" -> key=name(value);
                    case "--network" -> network=name(value);
                    case "-p" -> {
                        var ports=value.split(":",-1);
                        require(ports.length==2,"Use -p host:container.");
                        host=port(ports[0]); target=port(ports[1]);
                    }
                    case "-v" -> {
                        require(value.endsWith(":/data"),"Use a named volume such as store:/data.");
                        volume=name(value.substring(0,value.length()-6));
                    }
                    case "--memory" -> {
                        require(value.matches("[0-9]{1,5}m"),"Use MiB such as 128m.");
                        memory=Integer.parseInt(value.substring(0,value.length()-1));
                        require(memory>=6 && memory<=8192,"Use 6m to 8192m.");
                    }
                    case "--cpus" -> {
                        require(value.matches("[0-9](\\.[0-9]{1,2})?"),"Use a CPU limit such as 0.5.");
                        cpus=Double.parseDouble(value);
                        require(cpus>0 && cpus<=8,"Choose up to 8 CPUs.");
                    }
                    default -> throw new IllegalArgumentException("Unsupported option: "+flag);
                }
            }
            return launch(key,a.getLast(),host,target,volume,network,memory,cpus,false,start);
        }
        String launch(String key,String tag,int host,int target,String volume,String network,int memory,double cpus,boolean compose,boolean start) {
            require(images.containsKey(tag),"Unknown local image. Try docker images.");
            require(!containers.containsKey(key) && containers.size()<24,"Name in use or container limit reached.");
            require(networks.contains(network),"Unknown network.");
            require(compose || !volume.equals(DATA) || volumes.containsKey(DATA),"demo_data is created by Compose.");
            if (!volume.isEmpty()) volumes.putIfAbsent(volume,"");
            require(volumes.size()<=24,"Volume limit reached.");
            containers.put(key,new Container(nextId++,tag,images.get(tag),"created",host,target,volume,Set.of(network),
                    memory,cpus,compose,0,List.of("Created from "+tag)));
            return start ? lifecycle("start",key) : "Created "+key;
        }
        String lifecycle(String op,String key) {
            var c=get(key);
            if (op.equals("rm")) {
                require(!c.running(),"Stop the container before removal.");
                containers.remove(key);
                writable.remove(key);
                return "Removed "+key;
            }
            if (op.equals("stop")) {
                require(c.running(),"Not running.");
                containers.put(key,c.change("exited",c.networks(),"Stopped"));
                return "Stopped "+key;
            }
            if (c.host()!=0) for (var other : containers.values())
                require(other.id()==c.id() || !other.running() || other.host()!=c.host(),"Host port "+c.host()+" already in use.");
            if (!c.running() || op.equals("restart"))
                containers.put(key,c.started());
            return key+" running"+(c.host()!=0 && c.target()!=c.image().port()?" · No listener on mapped port "+c.target():"");
        }
        String resource(String kind,List<String> a) {
            require(!a.isEmpty(),"Choose create, inspect, ls or rm.");
            boolean network=kind.equals("network");
            var keys=network?networks:volumes.keySet();
            String op=a.getFirst();
            if (a.equals(List.of("ls"))) return String.join("\n",keys);
            require(a.size()>=2,"Supply a resource name.");
            String key=name(a.get(1));
            if (a.size()==2 && op.equals("create")) {
                require(!key.equals(network?NET:DATA),"This name is reserved for Compose.");
                require(keys.contains(key) || keys.size()<24,"Resource limit reached.");
                if (network) networks.add(key); else volumes.putIfAbsent(key,"");
                return key;
            }
            require(keys.contains(key),"Unknown "+kind);
            if (network && a.size()==3 && Set.of("connect","disconnect").contains(op)) {
                var c=get(a.getLast());
                var links=new TreeSet<>(c.networks());
                boolean changed=op.equals("connect")?links.add(key):links.remove(key);
                require(changed,"Network membership unchanged.");
                containers.put(a.getLast(),c.change(c.status(),links,op+" "+key));
                return "Networks: "+String.join(", ",links);
            }
            var attached=containers.entrySet().stream().filter(e -> network?e.getValue().networks().contains(key):e.getValue().volume().equals(key))
                    .map(Map.Entry::getKey).toList();
            if (a.size()==2 && op.equals("inspect")) return key+" · attached: "+attached;
            require(a.size()==2 && op.equals("rm") && attached.isEmpty() && !(network && key.equals("bridge")),
                    "Use inspect or remove an unused custom resource.");
            keys.remove(key);
            return "Removed "+key;
        }
        String compose(List<String> args) {
            if (args.equals(List.of("config"))) return COMPOSE;
            if (args.equals(List.of("ps"))) return list(true,true);
            if (args.equals(List.of("logs"))) return containers.entrySet().stream().filter(e -> e.getValue().compose())
                    .map(e -> e.getKey()+": "+String.join(", ",e.getValue().logs())).collect(Collectors.joining("\n"));
            if (args.equals(List.of("up","-d"))) {
                networks.add(NET);
                require(networks.size()<=24,"Network limit reached.");
                for (String key : List.of(BACK,FRONT)) {
                    boolean front=key.equals(FRONT);
                    if (!containers.containsKey(key)) launch(key,front?WEB:CACHE,front?8080:0,front?80:0,front?"":DATA,NET,0,0,true,true);
                    else {
                        require(get(key).compose(),"Container name belongs to another project.");
                        if (!get(key).networks().contains(NET)) resource("network",List.of("connect",NET,key));
                        lifecycle("start",key);
                    }
                }
                return list(true,true);
            }
            require(args.equals(List.of("down")) || args.equals(List.of("down","-v")),"Use compose config, up -d, ps, logs or down [-v].");
            for (String key : List.of(FRONT,BACK)) {
                if (!containers.containsKey(key) || !get(key).compose()) continue;
                if (get(key).running()) lifecycle("stop",key);
                lifecycle("rm",key);
            }
            if (networks.contains(NET)) resource("network",List.of("rm",NET));
            if (args.size()==2 && volumes.containsKey(DATA)) resource("volume",List.of("rm",DATA));
            return "Project down.";
        }
    }
}
