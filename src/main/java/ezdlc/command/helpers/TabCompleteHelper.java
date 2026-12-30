package ezdlc.command.helpers;

import ezdlc.command.Command;
import ezdlc.command.CommandManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public class TabCompleteHelper {
    private final List<String> completions;
    private String prefix = "";
    private boolean sorted = false;

    public TabCompleteHelper() {
        this.completions = new ArrayList<>();
    }

    public TabCompleteHelper append(String... strings) {
        if (strings != null) {
            for (String s : strings) {
                if (s != null) {
                    completions.add(s);
                }
            }
        }
        return this;
    }

    public TabCompleteHelper addCommands(CommandManager manager) {
        if (manager != null) {
            return addCommands(manager.getCommands());
        }
        return this;
    }

    public TabCompleteHelper addCommands(List<Command> commands) {
        if (commands != null) {
            for (Command cmd : commands) {
                if (cmd == null) continue;
                completions.add(cmd.getName());
                for (String alias : cmd.getAliases()) {
                    if (alias != null) {
                        completions.add(alias);
                    }
                }
            }
        }
        return this;
    }

    public TabCompleteHelper filterPrefix(String prefix) {
        this.prefix = prefix == null ? "" : prefix.toLowerCase();
        return this;
    }

    public TabCompleteHelper sortAlphabetically() {
        this.sorted = true;
        return this;
    }

    public TabCompleteHelper prepend(String... strings) {
        if (strings != null) {
            List<String> temp = new ArrayList<>();
            for (String s : strings) {
                if (s != null) {
                    temp.add(s);
                }
            }
            temp.addAll(completions);
            completions.clear();
            completions.addAll(temp);
        }
        return this;
    }

    public Stream<String> stream() {
        Stream<String> stream = completions.stream()
                .filter(s -> s != null && s.toLowerCase().startsWith(prefix))
                .distinct();

        if (sorted) {
            stream = stream.sorted(String.CASE_INSENSITIVE_ORDER);
        }

        return stream;
    }

    public List<String> toList() {
        return stream().toList();
    }

    public String[] toArray() {
        return stream().toArray(String[]::new);
    }
}