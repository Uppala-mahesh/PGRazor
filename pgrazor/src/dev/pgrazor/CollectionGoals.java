package dev.pgrazor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Saved collection goals and their read-only progress. Pure Java: no Android types and no
 * network or transfer work. A goal's target list is fixed when it is created; progress is
 * recalculated from the latest validated storage snapshot.
 */
final class CollectionGoals {
    private CollectionGoals() {}

    static final int MAX_TARGETS = 2000, KANTO_MAX = 151, MAX_SPECIES = 10000;

    enum Type {
        KANTO_SHINY("Kanto shiny", "Track shiny Kanto species 1–151 in storage."),
        MISSING_SHUNDOS("Missing shundos", "Species currently in storage without a shiny 15/15/15."),
        REGIONAL_FORMS("Regional / alternate forms", "Target species with any non-default form in storage."),
        XXL_SPECIES("XXL species", "Target species with an XXL in storage."),
        COSTUME_VARIANTS("Costume variants", "Target species with a costume in storage."),
        SELECTED_SPECIES("Selected species", "Track presence, shinies and perfect IVs for chosen species.");

        final String label, description;
        Type(String label, String description) { this.label = label; this.description = description; }
    }

    static int feedRules(Type type) {
        switch (type) {
            case SELECTED_SPECIES: return Hunt.ACTIVE | Hunt.MISSING;
            case KANTO_SHINY: return Hunt.ACTIVE | Hunt.SHINY | Hunt.MISSING_SHINY;
            case MISSING_SHUNDOS: return Hunt.ACTIVE | Hunt.SHINY | Hunt.PERFECT | Hunt.SKIP_SHUNDO;
            default: return 0;
        }
    }

    static final class Goal {
        final String id;
        final Type type;
        final List<Integer> targets;
        final long createdAt;

        Goal(String id, Type type, List<Integer> targets, long createdAt) {
            List<Integer> clean = new ArrayList<>(new LinkedHashSet<>(targets));
            Collections.sort(clean);
            this.id = id == null || id.isEmpty() ? String.valueOf(createdAt) : id.replace("|", "_");
            this.type = type;
            this.targets = Collections.unmodifiableList(clean);
            this.createdAt = createdAt;
        }

        String encode() {
            StringBuilder b = new StringBuilder();
            b.append(id).append('|').append(type.name()).append('|').append(createdAt).append('|');
            for (int i = 0; i < targets.size(); i++) { if (i > 0) b.append(','); b.append(targets.get(i)); }
            return b.toString();
        }
    }

    static final class Progress {
        final Goal goal;
        final int current, total;
        final List<Integer> missing;
        final String line, note;
        Progress(Goal goal, int current, int total, List<Integer> missing, String line, String note) {
            this.goal = goal; this.current = current; this.total = total;
            this.missing = Collections.unmodifiableList(missing);
            this.line = line; this.note = note;
        }
        boolean complete() { return total > 0 && current >= total; }
    }

    static final class Proposal {
        final boolean supported;
        final String message;
        final int mask;
        final String targets;
        final boolean focus;
        final List<String> notes;
        Proposal(boolean supported, String message, int mask, String targets, boolean focus, List<String> notes) {
            this.supported = supported; this.message = message; this.mask = mask; this.targets = targets;
            this.focus = focus; this.notes = Collections.unmodifiableList(new ArrayList<>(notes));
        }
        static Proposal unsupported(String message) {
            return new Proposal(false, message, 0, "", false, Collections.emptyList());
        }
    }

    static Goal kanto(long now, String id) {
        List<Integer> ids = new ArrayList<>();
        for (int dex = 1; dex <= KANTO_MAX; dex++) ids.add(dex);
        return new Goal(id, Type.KANTO_SHINY, ids, now);
    }

    static Goal fromSnapshot(Type type, CollectionData data, long now, String id) {
        if (data == null) throw new IllegalArgumentException("Read storage first.");
        List<Integer> ids;
        if (type == Type.KANTO_SHINY) return kanto(now, id);
        if (type == Type.MISSING_SHUNDOS) {
            ids = data.missingShundosTargets();
            if (ids.isEmpty()) throw new IllegalArgumentException("No species are missing a shundo in this snapshot.");
        } else {
            throw new IllegalArgumentException("Choose target species for this goal.");
        }
        return new Goal(id, type, ids, now);
    }

    static Goal selected(Type type, List<Integer> targets, long now, String id) {
        if (type == Type.KANTO_SHINY) return kanto(now, id);
        if (targets == null || targets.isEmpty()) throw new IllegalArgumentException("Choose at least one species.");
        List<Integer> valid = new ArrayList<>();
        for (Integer dex : new LinkedHashSet<>(targets)) {
            if (dex != null && dex >= 1 && dex <= MAX_SPECIES) valid.add(dex);
        }
        if (valid.isEmpty()) throw new IllegalArgumentException("Choose at least one valid species.");
        if (valid.size() > MAX_TARGETS) throw new IllegalArgumentException("Choose at most " + MAX_TARGETS + " species.");
        return new Goal(id, type, valid, now);
    }

    static String encode(List<Goal> goals) {
        StringBuilder b = new StringBuilder();
        if (goals == null) return "";
        for (Goal g : goals) {
            if (g == null) continue;
            if (b.length() > 0) b.append('\n');
            b.append(g.encode());
        }
        return b.toString();
    }

    static List<Goal> parse(String stored) {
        List<Goal> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            String[] parts = line.split("\\|", -1);
            if (parts.length != 4) continue;
            try {
                Type type = Type.valueOf(parts[1]);
                long created = Long.parseLong(parts[2]);
                List<Integer> ids = new ArrayList<>();
                if (!parts[3].isEmpty()) {
                    for (String s : parts[3].split(",")) {
                        int dex = Integer.parseInt(s.trim());
                        if (dex >= 1 && dex <= MAX_SPECIES) ids.add(dex);
                    }
                }
                if (ids.isEmpty() && type != Type.KANTO_SHINY) continue;
                if (ids.size() > MAX_TARGETS) ids = new ArrayList<>(ids.subList(0, MAX_TARGETS));
                if (type == Type.KANTO_SHINY) out.add(kanto(created, parts[0]));
                else out.add(new Goal(parts[0], type, ids, created));
            } catch (IllegalArgumentException ignored) { /* skip malformed saved goal */ }
        }
        return out;
    }

    static Progress evaluate(Goal goal, CollectionData data, long now) {
        if (goal == null) throw new IllegalArgumentException("goal");
        if (data == null) {
            return new Progress(goal, 0, goal.targets.size(), new ArrayList<>(goal.targets),
                "Read storage to evaluate this goal.",
                "Progress needs a verified storage snapshot for " + (goal.type == Type.KANTO_SHINY ? "Kanto 1–151." : goal.targets.size() + " target species."));
        }
        List<Integer> missing = new ArrayList<>();
        int current = 0, shiny = 0, perfect = 0, costumeNames = 0;
        for (int dex : goal.targets) {
            boolean ok;
            switch (goal.type) {
                case KANTO_SHINY: ok = data.hasShiny(dex); break;
                case MISSING_SHUNDOS: ok = data.hasShundo(dex); break;
                case REGIONAL_FORMS: ok = data.hasAlternateForm(dex); break;
                case XXL_SPECIES: ok = data.hasXXL(dex); break;
                case COSTUME_VARIANTS: ok = data.hasCostume(dex); costumeNames += data.costumes(dex).size(); break;
                case SELECTED_SPECIES: ok = data.owned(dex); break;
                default: ok = false;
            }
            if (ok) current++; else missing.add(dex);
            shiny += data.shinyCount(dex);
            perfect += data.perfectCount(dex);
        }
        int total = goal.targets.size();
        String stale = data.stale ? " This is a previous snapshot; read storage again to confirm." : "";
        String line, note;
        switch (goal.type) {
            case KANTO_SHINY:
                line = current + " / " + total + " Kanto species with a shiny in storage.";
                note = "Scope: the current storage snapshot only (Kanto species 1–151). Eggs and species not in storage do not count." + stale;
                break;
            case MISSING_SHUNDOS:
                line = current + " / " + total + " target species now have a shiny 15/15/15 in storage.";
                note = "Targets stay fixed to the species saved when the goal was created. Shundos are matched only inside the current storage snapshot; trades, transferred Pokémon and other accounts do not count." + stale;
                break;
            case REGIONAL_FORMS:
                line = current + " / " + total + " target species with a non-default form in storage.";
                note = "A form counts when the game reports a non-default form string. Regional classification is not asserted for every form." + stale;
                break;
            case XXL_SPECIES:
                line = current + " / " + total + " target species with an XXL in storage.";
                note = "Only specimens currently in storage count; an XXL that was transferred or never stored is unknown." + stale;
                break;
            case COSTUME_VARIANTS:
                line = current + " / " + total + " target species with a costume in storage · " + costumeNames + " named costume variant(s).";
                note = "Costume counts follow the game's costume string. An unnamed costume report is still retained in storage counts." + stale;
                break;
            default:
                line = current + " / " + total + " target species in storage · " + shiny + " shiny entries · " + perfect + " perfect entries.";
                note = "Presence in the current storage snapshot only; this is not Pokédex registration." + stale;
                break;
        }
        return new Progress(goal, current, total, missing, line, note);
    }

    /** Combines compatible goal filters with the user's current Smart Hunt rules without losing existing rules. */
    static int mergePrefill(int prefillMask, int currentMask) {
        int mask = (currentMask & ~Hunt.ACTIVE) | prefillMask | Hunt.ACTIVE;
        if ((prefillMask & Hunt.ZERO) != 0) mask &= ~(Hunt.PERFECT | Hunt.UPGRADE);
        if ((prefillMask & Hunt.PERFECT) != 0) mask &= ~Hunt.ZERO;
        if ((prefillMask & Hunt.UPGRADE) != 0) mask &= ~(Hunt.MISSING | Hunt.ZERO);
        if ((prefillMask & Hunt.MISSING) != 0) mask &= ~Hunt.UPGRADE;
        return mask;
    }

    /**
     * Compatible Smart Hunt prefilters for this goal. Existing hunt configuration is not changed here;
     * the UI shows this proposal for review, then opens HuntDialog prefilled and saves only on Start.
     */
    static Proposal proposal(Goal goal, CollectionData data, int currentMask) {
        if (data == null) return Proposal.unsupported("Read storage first to build targets for this goal.");
        if (data.stale) return Proposal.unsupported("Read storage again: the snapshot is previous.");
        Progress p = evaluate(goal, data, 0);
        List<String> notes = new ArrayList<>();
        int prefill = 0;
        boolean focus = true;
        List<Integer> huntTargets;
        switch (goal.type) {
            case KANTO_SHINY:
                if (p.missing.isEmpty()) return Proposal.unsupported("Every Kanto target already has a shiny in this snapshot.");
                prefill |= Hunt.SHINY;
                huntTargets = p.missing;
                notes.add("Prefills " + huntTargets.size() + " Kanto species without a shiny in storage.");
                notes.add("Rule: Shiny confirmed in my encounter. Unknown traits do not match.");
                break;
            case MISSING_SHUNDOS:
                if (p.missing.isEmpty()) return Proposal.unsupported("Every target already has a shiny 15/15/15 in this snapshot.");
                prefill |= Hunt.SHINY | Hunt.PERFECT | Hunt.SKIP_SHUNDO;
                huntTargets = p.missing;
                notes.add("Prefills " + huntTargets.size() + " species still missing a shiny 15/15/15.");
                notes.add("Requires a confirmed shiny with perfect IVs. Storage is checked again after a catch.");
                break;
            case COSTUME_VARIANTS:
                if (p.missing.isEmpty()) return Proposal.unsupported("Every target already has a costume in this snapshot.");
                prefill |= Hunt.COSTUME;
                huntTargets = p.missing;
                notes.add("Prefills " + huntTargets.size() + " target species without a costume in storage.");
                notes.add("Rule: Costume reported. Smart Hunt cannot require one particular costume string.");
                break;
            case SELECTED_SPECIES:
                if (p.missing.isEmpty()) return Proposal.unsupported("Every selected species is already in storage.");
                prefill |= Hunt.MISSING;
                huntTargets = p.missing;
                notes.add("Prefills " + huntTargets.size() + " selected species absent from storage.");
                notes.add("Rule: Species absent from storage.");
                break;
            case REGIONAL_FORMS:
                return Proposal.unsupported("Smart Hunt has no form rule, so there are no compatible prefilters for this goal.");
            case XXL_SPECIES:
                return Proposal.unsupported("Smart Hunt has no XXL size rule, so there are no compatible prefilters for this goal.");
            default:
                return Proposal.unsupported("No compatible Smart Hunt prefilters.");
        }
        if (huntTargets.size() > MAX_TARGETS) {
            huntTargets = new ArrayList<>(huntTargets.subList(0, MAX_TARGETS));
            notes.add("Target list limited to " + MAX_TARGETS + " species; extra targets were left out.");
        }
        int mask = mergePrefill(prefill, currentMask);
        int kept = (currentMask & ~Hunt.ACTIVE) & ~prefill;
        if (kept != 0) notes.add("Existing Smart Hunt rules that do not conflict stay selected.");
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < huntTargets.size(); i++) { if (i > 0) ids.append(','); ids.append(huntTargets.get(i)); }
        notes.add("Your current saved Smart Hunt stays unchanged until you review the prefilled dialog and tap " + (currentMask != 0 ? "Apply" : "Start hunt") + ".");
        return new Proposal(true, "Review these prefilters before Smart Hunt opens.", mask, ids.toString(), focus, notes);
    }

    static String proposalText(Goal goal, Proposal p, CollectionData data, int currentMask) {
        StringBuilder b = new StringBuilder();
        b.append("Goal: ").append(goal.type.label).append(" · ").append(goal.targets.size()).append(" target species\n\n");
        if (!p.supported) { b.append(p.message); return b.toString(); }
        b.append(p.message).append('\n');
        for (String note : p.notes) b.append("• ").append(note).append('\n');
        int examples = 0;
        List<String> names = new ArrayList<>();
        if (data != null && p.targets != null && !p.targets.isEmpty()) {
            for (String s : p.targets.split(",")) {
                try { names.add(data.name(Integer.parseInt(s))); }
                catch (NumberFormatException ignored) {}
                if (++examples >= 8) break;
            }
            if (!names.isEmpty()) b.append("\nTargets include: ").append(CollectionData.join(names, ", "))
                .append(p.targets.split(",").length > names.size() ? "…" : "");
        }
        b.append("\n\nTap ").append(currentMask != 0 ? "Apply" : "Start hunt")
            .append(" only after checking the dialog. Cancel leaves your saved Smart Hunt unchanged.");
        b.append("\nChoose local catching, walking or teleporting in Smart Hunt. Starting a travel run automatically visits reachable matches.");
        return b.toString().trim();
    }

    static List<Integer> parseIds(String ids) {
        List<Integer> out = new ArrayList<>();
        if (ids == null) return out;
        for (String s : ids.split(",")) {
            try {
                int dex = Integer.parseInt(s.trim());
                if (dex >= 1 && dex <= MAX_SPECIES) out.add(dex);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    static String normalizeTargets(String ids) {
        if (ids == null) return "";
        LinkedHashSet<Integer> set = new LinkedHashSet<>();
        for (String s : ids.split(",")) {
            try {
                int dex = Integer.parseInt(s.trim());
                if (dex >= 1 && dex <= MAX_SPECIES) set.add(dex);
            } catch (NumberFormatException ignored) {}
        }
        StringBuilder b = new StringBuilder();
        for (int dex : set) { if (b.length() > 0) b.append(','); b.append(dex); }
        return b.toString();
    }

    static String typeLabel(String name) {
        try { return Type.valueOf(name).label; } catch (RuntimeException e) { return name; }
    }

    static String idFor(long now, int index) { return Long.toString(now, 36) + "-" + index; }
    static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }
}
