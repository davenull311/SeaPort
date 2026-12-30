package cmsc335.project4;

import java.util.*;

/**
 * Port-local worker index. Requirements form a multiset, so two occurrences
 * of 'welder' require two different people. Only the simulation mutates it.
 */
final class ResourcePool {
    final List<Person> people = new ArrayList<>();
    private final Map<String, List<Person>> skills = new LinkedHashMap<>();

    void add(Person person) {
        people.add(person);
        skills.computeIfAbsent(person.getSkill(), ignored -> new ArrayList<>()).add(person);
    }

    /** Distinguish a permanent shortage from a crew that will return later. */
    String shortage(Job job) {
        for (var need : job.requirements.entrySet()) {
            int total = skills.getOrDefault(need.getKey(), List.of()).size();
            if (total < need.getValue())
                return "Needs " + need.getValue() + " × " + need.getKey() + ", port has " + total;
        }
        return "";
    }

    /** Gather first, then commit all assignments together or none at all. */
    boolean reserve(Job job) {
        List<Person> candidates = new ArrayList<>();
        for (var need : job.requirements.entrySet()) {
            List<Person> free = skills.get(need.getKey()).stream()
                .filter(person -> person.assignment == null).limit(need.getValue()).toList();
            if (free.size() < need.getValue()) return false;
            candidates.addAll(free);
        }
        candidates.forEach(person -> person.assignment = job);
        job.workers.addAll(candidates);
        return true;
    }
}
