package com.github.posclean.infrastructure.adapter.web;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A template decides nothing: it moves what it was handed to the page. This test reads
 * every template of the application and holds each Thymeleaf attribute to a small
 * grammar, in which a decision cannot be written.
 *
 * <ul>
 *     <li>A variable expression is a path into what the template was handed
 *     ({@code ${view.itemForm.quantity}}, {@code ${line.total}}) and stands alone in its
 *     attribute: no method call, no comparison, no negation, no {@code ?.}, no ternary,
 *     no {@code and}.</li>
 *     <li>A URL is written in the template; a variable only fills a placeholder of its
 *     path.</li>
 *     <li>The attributes are those listed in {@link #GRAMMAR}. Another one is added
 *     there, on purpose, with the form its value may take.</li>
 * </ul>
 *
 * <p>The grammar says how an expression is written, not whether its path exists: a view
 * is a typed object, so a path which names nothing fails the rendering (see
 * {@code OneWayFlowIT}).
 */
class TemplateGrammarTest {

    static final Path TEMPLATES = Path.of("src/main/resources/templates");

    static final String NAME = "[A-Za-z][A-Za-z0-9]*";
    static final String PATH = NAME + "(\\." + NAME + ")*";
    static final String VARIABLE = "\\$\\{" + PATH + "\\}";

    // th:if="${view.taxed}"
    static final Pattern VARIABLE_ALONE = Pattern.compile(VARIABLE);

    // th:each="line : ${view.lines}"
    static final Pattern EACH = Pattern.compile(NAME + " : " + VARIABLE);

    // hx:post="@{/sales/{saleId}/lines(saleId=${view.saleId})}"
    static final Pattern LINK = Pattern.compile(
            "@\\{[A-Za-z0-9/{}._-]*(\\(" + NAME + "=" + VARIABLE + "(," + NAME + "=" + VARIABLE + ")*\\))?\\}");

    // th:replace="~{checkout/sale :: sale}"
    static final Pattern FRAGMENT = Pattern.compile("~\\{[A-Za-z0-9/_-]+ :: [A-Za-z0-9_-]+\\}");

    // th:fragment="sale"
    static final Pattern FRAGMENT_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    static final Map<String, Pattern> GRAMMAR = Map.ofEntries(
            entry("th:if", VARIABLE_ALONE),
            entry("th:unless", VARIABLE_ALONE),
            entry("th:text", VARIABLE_ALONE),
            entry("th:value", VARIABLE_ALONE),
            entry("th:autofocus", VARIABLE_ALONE),
            entry("th:each", EACH),
            entry("th:href", LINK),
            entry("th:src", LINK),
            entry("hx:post", LINK),
            entry("th:replace", FRAGMENT),
            entry("th:fragment", FRAGMENT_NAME));

    static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    static final Pattern ATTRIBUTE = Pattern.compile("\\b(th|hx):([A-Za-z-]+)\\s*=\\s*\"([^\"]*)\"");

    // an attribute of a dialect which ATTRIBUTE did not read: its value is not in
    // double quotes
    static final Pattern ATTRIBUTE_WRITTEN_ANOTHER_WAY = Pattern.compile("\\b(th|hx):[A-Za-z-]+\\s*=");

    // what would bring an expression into the page without an attribute of a dialect
    static final List<String> OTHER_WAYS_IN = List.of("${", "*{", "[[", "[(", "data-th-");

    @Test
    void templatesOfTheApplicationKeepToTheGrammar() throws IOException {
        List<Path> templates;
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            templates = files.filter(file -> file.toString().endsWith(".html")).toList();
        }
        // a wrong directory would make this test pass on nothing
        assertThat(templates).extracting(template -> template.getFileName().toString())
                .contains("sale.html", "checkout.html");

        List<String> violations = new ArrayList<>();
        for (Path template : templates) {
            for (String violation : violationsIn(Files.readString(template))) {
                violations.add(TEMPLATES.relativize(template) + ": " + violation);
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void whatTheTemplatesAreWrittenWithIsInTheGrammar() {
        assertThat(violationsIn("""
                <section th:fragment="sale">
                    <p th:if="${view.taxed}" th:text="${view.total}">5.40</p>
                    <p th:unless="${view.withLines}">No items yet.</p>
                    <tr th:each="line : ${view.lines}"><td th:text="${line.total}">5.00</td></tr>
                    <form th:if="${view.itemForm}" hx:post="@{/sales/{saleId}/lines(saleId=${view.saleId})}"
                          hx-target="#register">
                        <input th:value="${view.itemForm.itemId}" th:autofocus="${view.itemForm.focused}">
                    </form>
                    <button hx:post="@{/sales}">Start a new sale</button>
                    <a th:href="@{/sales/{saleId}(saleId=${saleId})}">Sale</a>
                    <header th:replace="~{checkout/layout :: header}"></header>
                </section>
                """)).isEmpty();
    }

    // each of these was in a template of the checkout before the templates were handed
    // a view
    @Test
    void decisionWrittenInTemplateIsRefused() {
        List<String> decisions = List.of(
                "<form th:if=\"${options.contains('ENTER_ITEM')}\">",
                "<p th:unless=\"${sale.acceptsItems()}\">",
                "<td th:if=\"${line.itemId != null}\">",
                "<td th:if=\"${line.itemId == null}\">",
                "<th th:text=\"${sale.tax == null} ? 'Running total' : 'Subtotal'\">",
                "<span th:text=\"${sale.overrideGrantedBy?.value}\">",
                "<input th:autofocus=\"${!options.contains('ENTER_ITEM_AT_MANUAL_PRICE')}\">",
                "<td th:text=\"${line.total().amount}\">",
                "<li th:with=\"recoverable=${options.contains('REQUEST_RECOVERY')}\">");

        for (String decision : decisions) {
            assertThat(violationsIn(decision)).as(decision).isNotEmpty();
        }
    }

    @Test
    void decisionWrittenAroundTheVariablesIsRefused() {
        List<String> decisions = List.of(
                "<p th:if=\"${view.taxed} and ${view.withLines}\">",
                "<p th:if=\"not ${view.taxed}\">",
                "<p th:if=\"${view.total} == null\">",
                "<p th:text=\"${view.taxed} ? ${view.total} : ${view.subtotal}\">",
                "<p th:text=\"|Total ${view.total}|\">",
                "<div th:switch=\"${view.status}\">",
                "<a th:href=\"@{${view.url}}\">",
                "<a th:href=\"@{/sales/{saleId}(saleId=${view.sale.id()})}\">");

        for (String decision : decisions) {
            assertThat(violationsIn(decision)).as(decision).isNotEmpty();
        }
    }

    @Test
    void expressionWhichIsNotInAnAttributeOfTheGrammarIsRefused() {
        List<String> waysIn = List.of(
                "<p>[[${view.total}]]</p>",
                "<p>[(${view.total})]</p>",
                "<p th:if='${view.taxed}'>",
                "<p data-th-if=\"${view.taxed}\">",
                "<p th:object=\"${view}\"><span th:text=\"*{total}\"></span></p>",
                "<p title=\"${view.total}\">");

        for (String wayIn : waysIn) {
            assertThat(violationsIn(wayIn)).as(wayIn).isNotEmpty();
        }
    }

    // a comment may quote any expression: Thymeleaf evaluates none of it
    @Test
    void commentIsNotRead() {
        assertThat(violationsIn("""
                <!-- before, this was th:if="${sale.acceptsItems()}" -->
                <!--/*@thymesVar id="view" type="com.example.SaleView"*/-->
                <p th:if="${view.awaitingPayment}">The sale awaits payment.</p>
                """)).isEmpty();
    }

    /**
     * What a template has which the grammar does not allow, one entry per finding; none
     * for a template which keeps to it.
     */
    static List<String> violationsIn(String template) {
        String text = COMMENT.matcher(template).replaceAll("");
        List<String> violations = new ArrayList<>();

        Matcher attribute = ATTRIBUTE.matcher(text);
        while (attribute.find()) {
            String name = attribute.group(1) + ":" + attribute.group(2);
            String value = attribute.group(3);
            Pattern allowed = GRAMMAR.get(name);
            if (allowed == null) {
                violations.add("%s is no attribute of the grammar (its value is \"%s\")".formatted(name, value));
            } else if (!allowed.matcher(value).matches()) {
                violations.add("%s=\"%s\" is not written as the grammar allows".formatted(name, value));
            }
        }

        // whatever is left may not hold an expression at all
        String rest = ATTRIBUTE.matcher(text).replaceAll("");
        if (ATTRIBUTE_WRITTEN_ANOTHER_WAY.matcher(rest).find()) {
            violations.add("an attribute of a dialect has a value which is not in double quotes");
        }
        for (String wayIn : OTHER_WAYS_IN) {
            if (rest.contains(wayIn)) {
                violations.add("\"%s\" outside the attributes of the grammar".formatted(wayIn));
            }
        }
        return violations;
    }

}
