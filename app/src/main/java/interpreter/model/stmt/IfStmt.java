package interpreter.model.stmt;

import interpreter.exceptions.MyException;
import interpreter.exceptions.StatementException;
import interpreter.model.PrgState;
import interpreter.model.exp.IExp;
import interpreter.model.value.BoolValue;
import interpreter.model.value.IValue;

import java.util.Optional;

public record IfStmt(IExp cond, IStmt thens, IStmt elses) implements IStmt {
    @Override
    public Optional<PrgState> execute(PrgState state) throws MyException {
        IValue condVal = cond.eval(state.getSymTable(), state.getHeap());

        if (!(condVal instanceof BoolValue(boolean b))) {
            throw new StatementException("condition expression is not a boolean");
        }

        if (b) {
            state.getExeStack().push(thens);
        } else {
            state.getExeStack().push(elses);
        }

        return Optional.empty();
    }

    @Override
    public String toString() {
        return "if " + cond + " then " + thens + " else " + elses;
    }
}
