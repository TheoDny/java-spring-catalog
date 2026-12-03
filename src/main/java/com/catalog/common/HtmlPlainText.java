package com.catalog.common;

public final class HtmlPlainText {

    private HtmlPlainText() {
    }

    public static String toPlain(String html) {
        if (html == null) {
            return "";
        }
        String stripped = DescriptionHtml.sanitize(html)
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("\\s+", " ")
                .trim();
        return stripped;
    }
}
