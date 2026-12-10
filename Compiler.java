import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class Compiler {
	
	public static void main(String[] args) throws IOException {

	    String mode = args[0];
	    Path inputFile = null;
	    Path outputFile = null;
	    boolean optimizedFlag = false;

	    for (int i = 1; i < args.length; i++) {
	        switch (args[i]) {
	            case "-i":
	                inputFile = Path.of("resources", args[++i]);
	                break;
	            case "-o":
	                outputFile = Path.of("resources", args[++i]);
	                break;
	            case "--optimize":
	                optimizedFlag = true;
	                break;
	            default:
	                System.err.println("Unknown option: " + args[i]);
	                System.exit(1);
	        }
	    }

	    // front end case
	    if(mode.equals("frontend")) {
	    	String data = Files.readString(inputFile);
	    	
		    String tokens = StateTransitionTable.scan(data); // new method in stateTransitionTable
		    
		    Parser.loadScannerTokens(tokens); 
		    Parser.next = Parser.next_token();
		    Parser.parse_PROGRAM();
		    
		    List<String> atoms = Parser.atoms;
		    if (optimizedFlag) {
				atoms = GlobalOptimizer.optimize(atoms);
				GlobalOptimizer.printStats();
			}
		    
		    Files.write(outputFile, atoms);
	    }
	    
	    else if (mode.equals("backend")){
	    	CodeGenerator.generate(inputFile);
			if (optimizedFlag) {
				LocalOptimizer.optimize();
				LocalOptimizer.printStats();
			}
	    	CodeGenerator.write(outputFile);
	    }
	    else {
	    	System.err.println("Invalid arguement: " + mode);
	    	System.exit(0);
	    }
	}
}
