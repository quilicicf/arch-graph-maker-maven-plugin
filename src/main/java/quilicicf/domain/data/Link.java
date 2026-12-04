package quilicicf.domain.data;

import java.util.Comparator;
import java.util.SortedSet;

import static java.util.Comparator.comparing;

/**
 * A dependency from a node to another module.
 *
 * @param target   The artifactId of the module depended upon
 * @param profiles The profiles declaring the dependency; empty if it is declared outside of any profile
 */
public record Link(String target, SortedSet<String> profiles) implements Comparable<Link> {
	private static final Comparator<Link> ORDER = comparing(Link::label).thenComparing(Link::target);

	public boolean isDashed () {
		return !profiles.isEmpty();
	}

	public String label () {
		return String.join(", ", profiles);
	}

	@Override
	public int compareTo (final Link other) {
		return ORDER.compare(this, other);
	}
}
