package dev.anatomist.spring;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;

import java.util.List;
import java.util.Optional;

final class AnnotationSupport {
    private AnnotationSupport() {
    }

    static List<String> names(NodeList<AnnotationExpr> annotations) {
        return annotations.stream().map(AnnotationSupport::name).toList();
    }

    static String name(AnnotationExpr annotation) {
        return annotation.getName().getIdentifier();
    }

    static Optional<AnnotationExpr> find(NodeList<AnnotationExpr> annotations, String name) {
        return annotations.stream().filter(annotation -> name(annotation).equals(name)).findFirst();
    }

    static Optional<AnnotationExpr> findAny(NodeList<AnnotationExpr> annotations, List<String> names) {
        return annotations.stream().filter(annotation -> names.contains(name(annotation))).findFirst();
    }

    static Optional<String> value(AnnotationExpr annotation, String key) {
        if (annotation instanceof SingleMemberAnnotationExpr single && ("value".equals(key) || key.isBlank())) {
            return Optional.of(clean(single.getMemberValue()));
        }
        if (annotation instanceof NormalAnnotationExpr normal) {
            return normal.getPairs().stream()
                    .filter(pair -> pair.getNameAsString().equals(key))
                    .map(MemberValuePair::getValue)
                    .map(AnnotationSupport::clean)
                    .findFirst();
        }
        return Optional.empty();
    }

    static String clean(Expression expression) {
        String value = expression.toString().replace("\"", "").trim();
        if (value.startsWith("{") && value.endsWith("}")) {
            return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }
}
