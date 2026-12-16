package dev.pomforge.app;

import dev.pomforge.generate.ElementKind;
import dev.pomforge.generate.Names;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.model.ValidatedLocator;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Rows of the review table. Include, field name and locator can be edited. */
public class ElementTableModel extends AbstractTableModel {
    static final int INCLUDE = 0, NAME = 1, KIND = 2, LOCATOR = 3, SCORE = 4, NOTES = 5;
    private static final String[] COLS = {"Use", "Field name", "Kind", "Locator", "Score", "Notes"};
    private List<PageElement> rows = new ArrayList<>();
    private TargetLanguage lang = TargetLanguage.JAVA;
    private Runnable onEdit = () -> { };

    public void setRows(List<PageElement> rows, TargetLanguage lang) {
        this.rows = rows;
        this.lang = lang;
        fireTableDataChanged();
    }

    public void setOnEdit(Runnable r) {
        this.onEdit = r;
    }

    public PageElement row(int i) {
        return rows.get(i);
    }

    public int indexOf(PageElement e) {
        return rows.indexOf(e);
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLS.length;
    }

    @Override
    public String getColumnName(int c) {
        return COLS[c];
    }

    @Override
    public Class<?> getColumnClass(int c) {
        return switch (c) {
            case INCLUDE -> Boolean.class;
            case SCORE -> Integer.class;
            case LOCATOR -> ValidatedLocator.class;
            default -> String.class;
        };
    }

    @Override
    public boolean isCellEditable(int r, int c) {
        PageElement e = rows.get(r);
        boolean usable = e.primary != null && e.primary.passes();
        return (c == INCLUDE && usable) || c == NAME || (c == LOCATOR && passing(e).size() > 1);
    }

    static List<ValidatedLocator> passing(PageElement e) {
        return e.alternatives.stream().filter(ValidatedLocator::passes).toList();
    }

    @Override
    public Object getValueAt(int r, int c) {
        PageElement e = rows.get(r);
        return switch (c) {
            case INCLUDE -> e.include && e.primary != null && e.primary.passes();
            case NAME -> e.fieldName;
            case KIND -> ElementKind.of(e.source).name().toLowerCase() + (e.repeated ? " x" + e.repeatCount : "");
            case LOCATOR -> e.primary;
            case SCORE -> e.confidence();
            case NOTES -> notes(e);
            default -> "";
        };
    }

    static String notes(PageElement e) {
        List<String> n = new ArrayList<>();
        if (e.primary == null || !e.primary.passes()) n.add("Not verified");
        if (e.conditional) n.add("Shown after " + (e.source.revealedBy == null ? "an action" : e.source.revealedBy.replaceFirst("^click ", "clicking ")));
        n.addAll(e.warnings.stream().filter(w -> !w.startsWith("Confidence")).toList());
        return String.join(". ", n);
    }

    @Override
    public void setValueAt(Object v, int r, int c) {
        PageElement e = rows.get(r);
        switch (c) {
            case INCLUDE -> e.include = (Boolean) v;
            case NAME -> {
                String name = String.valueOf(v).trim();
                if (!Names.isIdentifier(name, lang)) return;
                e.fieldName = name;
                List<String> words = Names.words(name.replace('_', ' '));
                e.nameWords = new ArrayList<>(words);
            }
            case LOCATOR -> {
                if (v instanceof ValidatedLocator vl && vl.passes()) {
                    if (e.primary != vl) e.backup = e.primary;
                    e.primary = vl;
                }
            }
            default -> {
                return;
            }
        }
        fireTableRowsUpdated(r, r);
        onEdit.run();
    }
}
