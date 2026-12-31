package com.devlearn.practice;

import com.devlearn.practice.GitSandbox.Commit;
import com.devlearn.practice.GitSandbox.State;
import java.util.*;

/** Shared immutable object pool, separate server refs and last-fetched local refs. */
public record GitRemote(Map<String,Integer> server, Map<String,Integer> tracking, Set<Integer> unfetched,
                        Review review) {
    public enum Phase { OPEN, APPROVED, MERGED }
    public record Review(String branch, int base, int tip, Phase phase) {}
    public GitRemote {
        server = Map.copyOf(server);
        tracking = Map.copyOf(tracking);
        unfetched = Set.copyOf(unfetched);
    }

    static GitRemote at(int main) {
        var refs = Map.of("main",main);
        return new GitRemote(refs,refs,Set.of(),null);
    }

    public Set<Integer> published(State state) {
        var ids = new HashSet<Integer>();
        for (int tip : server.values()) ids.addAll(state.ancestors(tip));
        return ids;
    }

    public String distance(State state) {
        var tip = tracking.get(state.branch());
        if (tip == null) return state.detached() ? "Detached HEAD" : "No matching origin branch.";
        var local = state.ancestors(state.head().id());
        var other = state.ancestors(tip);
        int ahead = local.size(), behind = other.size();
        local.retainAll(other);
        return "origin/" + state.branch() + " · ahead " + (ahead-local.size()) + " · behind " + (behind-local.size());
    }

    State peer(State state, String path, String value) {
        var history = new ArrayList<>(state.commits());
        if (history.size() >= GitSandbox.LIMIT) throw new IllegalArgumentException("100 commits reached.");
        int parent = server.get("main"), id = history.size();
        var files = new TreeMap<>(history.get(parent).files());
        if (value.equals(files.put(path,value))) throw new IllegalArgumentException("No teammate change.");
        history.add(new Commit(id,"Teammate updated " + path,List.of(parent),files));
        var refs = new TreeMap<>(server);
        refs.put("main",id);
        var hidden = new HashSet<>(unfetched);
        hidden.add(id);
        return state.sync(history,new GitRemote(refs,tracking,hidden,review));
    }

    State fetch(State state) {
        return state.sync(state.commits(),new GitRemote(server,server,Set.of(),review));
    }

    State push(State state, String name) {
        var tip = state.branches().get(name);
        if (tip == null) throw new IllegalArgumentException("Choose a local branch: git push origin main.");
        if (server.containsKey(name) && !state.ancestors(tip).contains(server.get(name)))
            throw new IllegalArgumentException("Push rejected (non-fast-forward). Fetch and integrate origin/" + name + " first.");
        var refs = new TreeMap<>(server);
        var cached = new TreeMap<>(tracking);
        refs.put(name,tip);
        cached.put(name,tip);
        return state.sync(state.commits(),new GitRemote(refs,cached,unfetched,review));
    }

    /** A simulated hosting service with a fast-forward-only review policy. */
    State request(State state, List<String> args) {
        int base = server.get("main");
        var refs = new TreeMap<>(server);
        Review next;
        if (args.size()==2 && args.getFirst().equals("open")) {
            String branch = args.getLast();
            Integer tip = server.get(branch);
            if (tip == null) throw new IllegalArgumentException("Push the source branch before opening a request.");
            if (tip == base || !state.ancestors(tip).contains(base))
                throw new IllegalArgumentException("Publish a branch with new work based on the latest server main.");
            next = new Review(branch,base,tip,Phase.OPEN);
        } else {
            if (review == null || review.phase()==Phase.MERGED)
                throw new IllegalArgumentException("Open a request first: pr open feature");
            if (base != review.base() || server.get(review.branch()) != review.tip())
                throw new IllegalArgumentException("Published tips changed. Update your branch and reopen the request.");
            if (args.equals(List.of("approve")) && review.phase()==Phase.OPEN) {
                next = new Review(review.branch(),base,review.tip(),Phase.APPROVED);
            } else if (args.equals(List.of("merge")) && review.phase()==Phase.APPROVED) {
                refs.put("main",review.tip());
                next = new Review(review.branch(),base,review.tip(),Phase.MERGED);
            } else throw new IllegalArgumentException("Use pr open feature, then pr approve, then pr merge.");
        }
        return state.sync(state.commits(),new GitRemote(refs,tracking,unfetched,next));
    }
}
