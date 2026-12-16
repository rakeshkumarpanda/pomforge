package dev.pomforge.generate;

import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.style.StyleProfile;

import java.util.ArrayList;
import java.util.List;

/** Everything the code writers need for one page. */
public class PageModel {
    public String className;
    public List<String> classWords = new ArrayList<>();
    public String url = "";
    public String title = "";
    public List<PageElement> elements = new ArrayList<>();
    public StyleProfile style;
    /** Element used by waitUntilLoaded. */
    public PageElement loadMarker;

    public TargetLanguage lang() {
        return style.language;
    }
}
