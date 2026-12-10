import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GlobalOptimizer {

	// positions of the fields in an atom: (op, left, right, result, comp, dest)
	static final int OP = 0;
	static final int LEFT = 1;
	static final int RIGHT = 2;
	static final int RESULT = 3;
	static final int DEST = 5;

	static int unreachableRemoved = 0;
	static int deadRemoved = 0;

	public static List<String> optimize(List<String> lines) {
		unreachableRemoved = 0;
		deadRemoved = 0;

		List<String[]> atoms = new ArrayList<>();
		for (String line : lines) {
			atoms.add(parse(line));
		}

		Set<String> outputs = findOutputs(atoms);

		removeUnreachable(atoms);   // only needs to run once
		removeDead(atoms, outputs); // repeats until nothing else is dead

		List<String> result = new ArrayList<>();
		for (String[] a : atoms) {
			result.add("(" + String.join(", ", a) + ")");
		}
		return result;
	}

	static void printStats() {
		System.out.println("Global optimizer removed " + unreachableRemoved + " unreachable and " + deadRemoved + " dead atoms");
	}

	// UNREACHABLE CODE

	// walk the program from atom 0, anything never visited can never run
	static void removeUnreachable(List<String[]> atoms) {
		Map<String, Integer> labels = findLabels(atoms);
		int n = atoms.size();
		boolean[] reachable = new boolean[n];
		List<Integer> work = new ArrayList<>();
		if (n > 0) work.add(0);

		while (!work.isEmpty()) {
			int i = work.remove(work.size() - 1);
			if (i >= n || reachable[i]) continue; // i == n means the program ended
			reachable[i] = true;
			work.addAll(successors(atoms, labels, i));
		}

		for (int i = n - 1; i >= 0; i--) { // backwards so indexes don't shift
			if (!reachable[i]) {
				atoms.remove(i);
				unreachableRemoved++;
			}
		}
	}

	// DEAD CODE

	// an atom is dead if it writes a variable that is never read again (liveness analysis)
	static void removeDead(List<String[]> atoms, Set<String> outputs) {
		boolean removed = true;
		while (removed) { // removing one atom can make an earlier one dead too
			removed = false;
			Map<String, Integer> labels = findLabels(atoms);
			int n = atoms.size();

			List<List<Integer>> next = new ArrayList<>();
			List<Set<String>> liveIn = new ArrayList<>();
			List<Set<String>> liveOut = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				next.add(successors(atoms, labels, i));
				liveIn.add(new HashSet<>());
				liveOut.add(new HashSet<>());
			}
			liveIn.add(new HashSet<>(outputs)); // index n is the end of the program

			boolean changed = true;
			while (changed) {
				changed = false;
				for (int i = n - 1; i >= 0; i--) {
					String[] a = atoms.get(i);

					Set<String> out = new HashSet<>();
					for (int s : next.get(i)) {
						out.addAll(liveIn.get(s));
					}

					Set<String> in = new HashSet<>(out);
					if (isWrite(a[OP])) in.remove(a[RESULT]); // kill first...
					if (isVariable(a[LEFT])) in.add(a[LEFT]); // ...then add reads, so x = x + 1 works
					if (isVariable(a[RIGHT])) in.add(a[RIGHT]);

					liveOut.set(i, out);
					if (!in.equals(liveIn.get(i))) {
						liveIn.set(i, in);
						changed = true;
					}
				}
			}

			for (int i = n - 1; i >= 0; i--) {
				String[] a = atoms.get(i);
				// DIV is kept because dividing by zero is a side effect
				if (isWrite(a[OP]) && !a[OP].equals("DIV") && !liveOut.get(i).contains(a[RESULT])) {
					atoms.remove(i);
					deadRemoved++;
					removed = true;
				}
			}
		}
	}

	// HELPERS

	// where can control go after atom i? (index n means the program ended)
	static List<Integer> successors(List<String[]> atoms, Map<String, Integer> labels, int i) {
		String[] a = atoms.get(i);
		List<Integer> result = new ArrayList<>();

		if (a[OP].equals("HLT")) {
			result.add(atoms.size());
			return result;
		}
		if (a[OP].equals("JMP") || a[OP].equals("TST")) {
			Integer target = labels.get(a[DEST]);
			if (target == null) {
				throw new RuntimeException("Undefined label: " + a[DEST]);
			}
			result.add(target);
			if (a[OP].equals("JMP")) return result; // jumps never fall through
		}
		result.add(i + 1);
		return result;
	}

	static Map<String, Integer> findLabels(List<String[]> atoms) {
		Map<String, Integer> labels = new HashMap<>();
		for (int i = 0; i < atoms.size(); i++) {
			if (atoms.get(i)[OP].equals("LBL")) {
				labels.put(atoms.get(i)[DEST], i);
			}
		}
		return labels;
	}

	// user variables are the program's results, so they stay live at the end
	// temporaries (T1, T2, ...) are not, which lets unused ones get removed
	static Set<String> findOutputs(List<String[]> atoms) {
		Set<String> outputs = new HashSet<>();
		for (String[] a : atoms) {
			if (isWrite(a[OP]) && !a[RESULT].matches("T\\d+")) {
				outputs.add(a[RESULT]);
			}
		}
		return outputs;
	}

	static boolean isWrite(String op) {
		return op.equals("MOV") || op.equals("ADD") || op.equals("SUB") || op.equals("MUL")
				|| op.equals("DIV") || op.equals("NEG") || op.equals("CLR");
	}

	// variables start with a letter, constants (5, -3, 2.5) and empty fields do not
	static boolean isVariable(String s) {
		return !s.isEmpty() && Character.isLetter(s.charAt(0));
	}

	// "(ADD, a, b, T1, , )" -> {"ADD", "a", "b", "T1", "", ""}
	static String[] parse(String line) {
		String text = line.trim();
		if (!text.startsWith("(") || !text.endsWith(")")) {
			throw new IllegalArgumentException("Invalid atom: " + line);
		}
		String[] parts = text.substring(1, text.length() - 1).split(",", -1);
		if (parts.length != 6) {
			throw new IllegalArgumentException("Invalid atom: " + line);
		}
		for (int i = 0; i < parts.length; i++) {
			parts[i] = parts[i].trim();
		}
		return parts;
	}
}
