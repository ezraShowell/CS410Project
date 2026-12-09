public class LocalOptimizer {

	static int loadsRemoved = 0;
	static int jumpsRemoved = 0;

	// runs after generate() and before write()
	static void optimize() {
		boolean changed = true;
		while (changed) {
			changed = false;
			if (redundantLoad()) changed = true;
			if (jumpOverJump()) changed = true;
		}
	}

	static void printStats() {
		System.err.println("Local optimizer: " + loadsRemoved + " loads removed, " + jumpsRemoved + " jumps removed");
	}

	// LOAD / STORE
	// keeps track of which symbol each register holds
	// if we LW a symbol the register already holds, the LW is useless
	// SW 4, T ; LW 4, T  ->  SW 4, T
	static boolean redundantLoad() {
		int[] holds = new int[16];
		clear(holds);

		for (int i = 0; i < CodeGenerator.code.size(); i++) {
			
			if (labelAt(i)) {
				clear(holds);
			}

			int word = CodeGenerator.code.get(i);
			int op = word >>> 28;
			int rt = (word >>> 24) & 0xF;

			if (op == CodeGenerator.LW) {
				int sym = symbolAt(i);
				if (holds[rt] == sym) {
					removeAt(i);
					loadsRemoved++;
					return true;
				}
				holds[rt] = sym;
			}
			else if (op == CodeGenerator.SW) {
				int sym = symbolAt(i);
				
				for (int r = 0; r < 16; r++) {
					if (holds[r] == sym) holds[r] = -1;
				}
				holds[rt] = sym;
			}
			else if (op >= CodeGenerator.CLR && op <= CodeGenerator.DIV) {
				// CLR, ADD, SUB, MUL and DIV all write to rt
				holds[rt] = -1;
			}
		}
		return false;
	}

	static boolean jumpOverJump() {
		for (int i = 0; i < CodeGenerator.code.size(); i++) {
			int word = CodeGenerator.code.get(i);
			int op = word >>> 28;
			Object[] cond = branchFix(i);

			// jump to the next instruction does nothing
			if (op == CodeGenerator.BAL && cond != null) {
				Integer addr = CodeGenerator.labels.get((String) cond[1]);
				if (addr != null && addr == (i + 1) * 4) {
					removeAt(i);
					jumpsRemoved++;
					return true;
				}
			}

			int inv = inverse(op);
			if (inv != -1 && cond != null && i + 1 < CodeGenerator.code.size()) {
				int next = CodeGenerator.code.get(i + 1);
				Object[] jump = branchFix(i + 1);

				if ((next >>> 28) == CodeGenerator.BAL && jump != null && !labelAt(i + 1)) {
					Integer addr = CodeGenerator.labels.get((String) cond[1]);
					if (addr != null && addr == (i + 2) * 4) {
						CodeGenerator.code.set(i, (inv << 28) | (word & 0x0FFFFFFF));
						cond[1] = jump[1];
						removeAt(i + 1);
						jumpsRemoved++;
						return true;
					}
				}
			}
		}
		return false;
	}

	static int inverse(int op) {
		switch (op) {
			case CodeGenerator.BEQ: return CodeGenerator.BNE;
			case CodeGenerator.BNE: return CodeGenerator.BEQ;
			case CodeGenerator.BLT: return CodeGenerator.BGE;
			case CodeGenerator.BGE: return CodeGenerator.BLT;
			case CodeGenerator.BGT: return CodeGenerator.BLE;
			case CodeGenerator.BLE: return CodeGenerator.BGT;
			default: return -1;
		}
	}

	// HELPERS

	static void clear(int[] holds) {
		for (int i = 0; i < holds.length; i++) {
			holds[i] = -1;
		}
	}

	// symbol index used by the LW/SW at this instruction
	static int symbolAt(int index) {
		for (int[] f : CodeGenerator.fixups) {
			if (f[0] == index) return f[1];
		}
		return -1;
	}

	// is there a label on this instruction
	static boolean labelAt(int index) {
		for (int addr : CodeGenerator.labels.values()) {
			if (addr == index * 4) return true;
		}
		return false;
	}

	// label fixup for the branch at this instruction, null if there isn't one
	static Object[] branchFix(int index) {
		for (Object[] f : CodeGenerator.labelFix) {
			if ((Integer) f[0] == index) return f;
		}
		return null;
	}

	// delete instruction k and move everything after it back by one
	static void removeAt(int k) {
		CodeGenerator.code.remove(k);

		for (int i = CodeGenerator.fixups.size() - 1; i >= 0; i--) {
			int[] f = CodeGenerator.fixups.get(i);
			if (f[0] == k) CodeGenerator.fixups.remove(i);
			else if (f[0] > k) f[0]--;
		}

		for (int i = CodeGenerator.labelFix.size() - 1; i >= 0; i--) {
			Object[] f = CodeGenerator.labelFix.get(i);
			int index = (Integer) f[0];
			if (index == k) CodeGenerator.labelFix.remove(i);
			else if (index > k) f[0] = index - 1;
		}

		for (String name : CodeGenerator.labels.keySet()) {
			int addr = CodeGenerator.labels.get(name);
			if (addr > k * 4) CodeGenerator.labels.put(name, addr - 4);
		}
	}
}