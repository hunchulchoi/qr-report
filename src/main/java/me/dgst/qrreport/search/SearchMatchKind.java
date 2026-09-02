package me.dgst.qrreport.search;

public enum SearchMatchKind {
    REPORT("보고서"),
    PRODUCT("제품"),
    ORGANIZATION("고객사"),
    TEST("시험");

    private final String label;

    SearchMatchKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
