package interpreter.model.stmt;

import interpreter.exceptions.MyException;
import interpreter.exceptions.StatementException;
import interpreter.model.PrgState;
import interpreter.model.exp.IExp;
import interpreter.model.value.StringValue;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Optional;

public record CloseRFileStmt(IExp exp) implements IStmt {
    @Override
    public Optional<PrgState> execute(PrgState state) throws MyException {
        if (!(exp.eval(state.getSymTable(), state.getHeap()) instanceof StringValue fileName)) {
            throw new StatementException("closeRFile: " + exp + " is not a string");
        }

        var fileTable = state.getFileTable();
        if (!fileTable.isDefined(fileName)) {
            throw new StatementException("closeRFile: file " + fileName.val() + " is not open");
        }

        BufferedReader reader = fileTable.lookup(fileName);
        try {
            reader.close();
            fileTable.remove(fileName);
        } catch (IOException e) {
            throw new StatementException("closeRFile: cannot close file " + fileName.val() + ": " + e.getMessage());
        }

        return Optional.empty();
    }

    @Override
    public String toString() {
        return "closeRFile(" + exp + ")";
    }
}
