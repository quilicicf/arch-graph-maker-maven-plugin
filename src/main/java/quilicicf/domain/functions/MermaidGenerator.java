package quilicicf.domain.functions;

import quilicicf.domain.data.Graph;
import quilicicf.domain.data.Link;
import quilicicf.domain.data.Node;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.lang.Math.min;
import static java.lang.String.format;
import static java.util.Arrays.stream;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.joining;

public final class MermaidGenerator {
	private MermaidGenerator () {}

	private static final Comparator<Node> NODE_ORDER = Comparator.comparing(Node::getId);
	private static final Comparator<Graph> GRAPH_ORDER = Comparator.comparing(Graph::getId);

	private static final List<String> LINK_COLORS = List.of(
		"#f27f96",
		"#dc89ba",
		"#ad8ab4",
		"#6e86b7",
		"#4dbaec",
		"#53c1be",
		"#98cd75"
	);

	public static String toMermaid (final Graph graph, final boolean shouldColorLinks) {
		final List<Node> allNodes = gatherAllNodes(graph);
		final List<String> allLinks = Stream.concat(
			allNodes.stream().flatMap(MermaidGenerator::generateLinks),
			allNodes.stream().flatMap(MermaidGenerator::generateDashedLinks)
		).toList();
		final Stream<String> colorization = shouldColorLinks
			? gatherColorization(allLinks.size())
			: Stream.of();
		return Stream.of(
				Stream.of("flowchart BT"),
				allNodes.stream().map(MermaidGenerator::generateNode),
				sortedSubGraphs(graph)
					.flatMap(MermaidGenerator::generateSubGraph),
				allLinks.stream(),
				colorization
			)
			.flatMap(identity())
			.collect(joining("\n"));
	}

	private static List<Node> gatherAllNodes (final Graph graph) {
		return Stream.of(
			sortedNodes(graph),
			sortedSubGraphs(graph).flatMap(MermaidGenerator::sortedNodes)
		).flatMap(identity()).toList();
	}

	private static Stream<Node> sortedNodes (final Graph graph) {
		return graph.getNodes().values().stream().sorted(NODE_ORDER);
	}

	private static Stream<Graph> sortedSubGraphs (final Graph graph) {
		return graph.getSubGraphs().values().stream().sorted(GRAPH_ORDER);
	}

	private static String generateNode (final Node node) {
		return format(
			"  %s(\"`**%s**\n%s`\")",
			node.getId().trim(),
			node.getId().trim(),
			processDescription(node.getDescription())
		);
	}

	private static String processDescription (final String description) {
		final String[] lines = description
			.trim()
			.split("\\n");
		return stream(lines)
			.map(String::trim)
			.map((line) -> format("  %s", line))
			.collect(joining("\n"));
	}

	private static Stream<String> generateSubGraph (final Graph subGraph) {
		return Stream.of(
			Stream.of(format("  subgraph \"`**Profile %s**`\"", subGraph.getId())),
			sortedNodes(subGraph)
				.map((node) -> format("    %s", node.getId())),
			Stream.of("  end")
		).flatMap(identity());
	}

	private static Stream<String> generateLinks (final Node node) {
		return node.getLinks()
			.stream()
			.filter((link) -> !link.isDashed())
			.sorted()
			.map((link) -> format("  %s --> %s", node.getId().trim(), link.target()));
	}

	private static Stream<String> generateDashedLinks (final Node node) {
		return node.getLinks()
			.stream()
			.filter(Link::isDashed)
			.sorted()
			.map((link) -> format("  %s -.->|\"%s\"| %s", node.getId().trim(), link.label(), link.target()));
	}

	private static Stream<String> gatherColorization (final int linksNumber) {
		final int colorsNumber = min(linksNumber, LINK_COLORS.size());
		return IntStream
			.range(0, colorsNumber)
			.boxed()
			.map((colorIndex) -> generateLinkStyle(colorIndex, colorsNumber, linksNumber));
	}

	private static String generateLinkStyle (final int colorIndex, final int colorsNumber, final int linksNumber) {
		final String linksToColor = IntStream
			.rangeClosed(0, linksNumber / colorsNumber)
			.boxed()
			.map((n) -> colorIndex + n * colorsNumber)
			.filter((n) -> n < linksNumber)
			.map(Object::toString)
			.collect(joining(","));
		return format("  linkStyle %s stroke: %s, stroke-width: 3px", linksToColor, LINK_COLORS.get(colorIndex));
	}
}
