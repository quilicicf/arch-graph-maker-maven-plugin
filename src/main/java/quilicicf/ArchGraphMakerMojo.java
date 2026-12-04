package quilicicf;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Profile;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.*;
import org.eclipse.aether.RepositorySystemSession;
import quilicicf.domain.data.DocType;
import quilicicf.domain.data.Graph;
import quilicicf.domain.data.Link;
import quilicicf.domain.data.Node;

import javax.inject.Inject;
import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.Map.Entry;
import java.util.stream.Stream;

import static java.nio.file.Files.exists;
import static java.util.function.Function.identity;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.*;
import static org.apache.maven.plugins.annotations.LifecyclePhase.COMPILE;
import static quilicicf.domain.functions.MermaidGenerator.toMermaid;
import static quilicicf.ports.FileSystem.replaceInDocFile;

@Mojo(name = "arch-graph-maker", defaultPhase = COMPILE, aggregator = true)
public class ArchGraphMakerMojo extends AbstractMojo {

	private final ProjectBuilder projectBuilder;

	/**
	 * The current repository/network configuration of Maven.
	 */
	@Parameter(defaultValue = "${repositorySystemSession}", readonly = true)
	private RepositorySystemSession session;

	@Parameter(defaultValue = "${session}", required = true, readonly = true)
	private MavenSession mavenSession;

	@Parameter(defaultValue = "${project}", required = true, readonly = true)
	MavenProject project;

	/**
	 * The projects in the current build. The effective-POM for
	 * each of these projects will written.
	 */
	@Parameter(defaultValue = "${reactorProjects}", required = true, readonly = true)
	private List<MavenProject> projects;

	@Parameter(defaultValue = "${project.basedir}", required = true, readonly = true)
	File baseDir;

	@Parameter(property = "shouldDisplayGraphInLogs", defaultValue = "false", required = false)
	boolean shouldDisplayGraphInLogs;

	@Parameter(property = "shouldColorLinks", defaultValue = "true", required = false)
	boolean shouldColorLinks;

	@Parameter(property = "relativePathToDocFile", defaultValue = "README.md", required = true)
	String relativePathToDocFile;

	@Parameter(property = "docType", defaultValue = "MARKDOWN", required = false)
	DocType docType;

	@Parameter(property = "startTag", defaultValue = "START: ARCHITECTURE SCHEMA", required = false)
	String startTag;

	@Parameter(property = "endTag", defaultValue = "END: ARCHITECTURE SCHEMA", required = false)
	String endTag;

	@Inject
	public ArchGraphMakerMojo (final ProjectBuilder projectBuilder) {
		super();
		this.projectBuilder = projectBuilder;
	}

	@Override
	public void execute () throws MojoFailureException {
		if (relativePathToDocFile.contains("..")) {
			throw new MojoFailureException("Cannot update doc files outside of the folder where the pom is.");
		}

		final Path docFilePath = baseDir.toPath().resolve(relativePathToDocFile);
		if (!exists(docFilePath)) {
			throw new MojoFailureException("Cannot find doc file: " + docFilePath);
		}

		getLog().debug("Start analysis of project %s".formatted(this.project.getArtifactId()));

		final Map<String, List<MavenProject>> profileChildren = groupByProfiles(findProfileChildren());
		final Graph graph = buildGraph(project, projects, profileChildren);
		final String mermaid = toMermaid(graph, shouldColorLinks);

		if (shouldDisplayGraphInLogs) {
			getLog().info(mermaid);
		}

		try {
			replaceInDocFile(docType, startTag, endTag, mermaid, docFilePath);
		} catch (final Exception e) {
			throw new MojoFailureException("Could not write in doc file", e);
		}
	}

	private Map<String, List<MavenProject>> findProfileChildren () {
		return project.getModel()
			.getProfiles()
			.stream()
			.collect(toMap(
				Profile::getId,
				this::findProfileChildren
			));
	}

	/**
	 * A module declared in several profiles must be displayed only once.
	 * Groups the modules by the exact set of profiles that declare them.
	 * The key of each group is the comma-separated list of these profiles' ids (sorted).
	 */
	private Map<String, List<MavenProject>> groupByProfiles (final Map<String, List<MavenProject>> childrenByProfile) {
		final Map<MavenProject, Set<String>> profilesByModule = new LinkedHashMap<>();
		new TreeMap<>(childrenByProfile).forEach((profileId, children) ->
			children.forEach((child) -> profilesByModule.computeIfAbsent(child, (key) -> new TreeSet<>()).add(profileId))
		);

		final Map<String, List<MavenProject>> modulesByProfiles = new TreeMap<>();
		profilesByModule.forEach((child, profileIds) ->
			modulesByProfiles.computeIfAbsent(String.join(", ", profileIds), (key) -> new ArrayList<>()).add(child)
		);
		return modulesByProfiles;
	}

	private List<MavenProject> findProfileChildren (final Profile profile) {
		return profile
			.getModules()
			.stream()
			.map(this::resolveProject)
			.filter(Objects::nonNull)
			.collect(toList());
	}

	/**
	 * Used to resolve modules that are not in {@link ArchGraphMakerMojo#projects}
	 * because they are only activated by profiles.
	 */
	private MavenProject resolveProject (final String module) {
		final Path projectPomPath = project.getModel()
			.getPomFile()
			.toPath()
			.getParent()
			.resolve(module)
			.resolve("pom.xml");
		try {
			getLog().debug("Start building project information for module %s".formatted(module));
			final ProjectBuildingRequest request = new DefaultProjectBuildingRequest(mavenSession.getProjectBuildingRequest())
				.setRepositorySession(session)
				.setResolveDependencies(false)
				.setProcessPlugins(false);
			return projectBuilder
				.build(projectPomPath.toFile(), request)
				.getProject();
		} catch (final ProjectBuildingException e) {
			getLog().warn("Impossible to resolve module %s from parent pom (use -X to see why)".formatted(module));
			getLog().debug("Problems while resolving module %s: %s".formatted(module, e.getMessage()));
			return null;
		}
	}

	private Graph buildGraph (
		final MavenProject parent,
		final List<MavenProject> standardProjects,
		final Map<String, List<MavenProject>> profileChildren
	) {

		final Model model = parent.getModel();
		final Set<String> knownModuleIds = gatherKnownModuleIds(standardProjects, profileChildren);
		final List<MavenProject> standardProjectsWithoutRoot = standardProjects.stream()
			.filter(not(parent::equals))
			.toList();
		final List<MavenProject> standardProjectsWithoutDefaultProfiles = this.filterDuplicatedProjects(standardProjectsWithoutRoot, profileChildren);
		return Graph.builder()
			.setId(model.getArtifactId())
			.setIsSubgraph(false)
			.setNodes(buildNodes(
				standardProjectsWithoutDefaultProfiles,
				knownModuleIds
			))
			.setSubGraphs(
				profileChildren
					.entrySet()
					.stream()
					.map((entry) -> buildSubGraph(entry, knownModuleIds))
					.collect(toMap(
						Graph::getId,
						identity()
					))
			)
			.build();
	}

	private List<MavenProject> filterDuplicatedProjects (final List<MavenProject> standardProjectsWithoutRoot, final Map<String, List<MavenProject>> profileChildren) {
		final List<MavenProject> fullListOfProfileChildren = profileChildren.values().stream().
			flatMap(Collection::stream)
			.toList();
		return standardProjectsWithoutRoot.stream()
			.filter(mavenProject -> this.isNotProfileChildren(mavenProject, fullListOfProfileChildren))
			.toList();
	}

	private boolean isNotProfileChildren (final MavenProject mavenProject, final List<MavenProject> fullListOfProfileChildren) {
		return !fullListOfProfileChildren.contains(mavenProject);
	}

	private Set<String> gatherKnownModuleIds (final List<MavenProject> standardProjects, final Map<String, List<MavenProject>> profileChildren) {
		return Stream.concat(
				standardProjects.stream(),
				profileChildren.values().stream().flatMap(Collection::stream)
			)
			.map(MavenProject::getArtifactId)
			.collect(toSet());
	}

	private Graph buildSubGraph (final Entry<String, List<MavenProject>> entry, final Set<String> knownModuleIds) {
		return Graph.builder()
			.setId(entry.getKey())
			.setIsSubgraph(true)
			.setNodes(buildNodes(entry.getValue(), knownModuleIds))
			.build();
	}

	private Map<String, Node> buildNodes (final List<MavenProject> children, final Set<String> knownModuleIds) {
		return children
			.stream()
			.map((child) -> buildNode(child, knownModuleIds))
			.collect(toMap(
				Node::getId,
				identity()
			));
	}

	private Node buildNode (final MavenProject project, final Set<String> knownModuleIds) {
		final Model model = project.getModel();
		return Node.builder()
			.setId(model.getArtifactId())
			.setDescription(coalesce(model.getDescription(), ""))
			.setLinks(buildLinks(project, knownModuleIds))
			.build();
	}

	/**
	 * Links are the same whatever the active profiles are:
	 * <ul>
	 *   <li>Dependencies declared outside of profiles are solid links.</li>
	 *   <li>Dependencies declared only in profiles are dashed links, labelled with these profiles.</li>
	 * </ul>
	 * The effective model merges the dependencies of active profiles, so it cannot tell where a dependency comes from.
	 * The original model is used to find out. Inactive profiles are not interpolated,
	 * so their dependencies' groupId may be a raw placeholder (e.g. <code>${project.groupId}</code>).
	 * <p>
	 * Limit: a dependency inherited from a parent POM and redeclared in a profile of the module is displayed dashed.
	 */
	private Set<Link> buildLinks (final MavenProject project, final Set<String> knownModuleIds) {
		final Model model = project.getModel();
		final Model originalModel = project.getOriginalModel();

		final Set<String> declaredOutsideProfiles = originalModel.getDependencies()
			.stream()
			.map(Dependency::getArtifactId)
			.collect(toSet());

		final Map<String, SortedSet<String>> profilesByTarget = new HashMap<>();
		originalModel.getProfiles().forEach((profile) ->
			profile.getDependencies()
				.stream()
				.filter((dependency) -> isInternalProfileDependency(dependency, model, knownModuleIds))
				.map(Dependency::getArtifactId)
				.forEach((target) -> profilesByTarget.computeIfAbsent(target, (key) -> new TreeSet<>()).add(profile.getId()))
		);

		final Stream<Link> solidLinks = model
			.getDependencies()
			.stream()
			.filter((dependency) -> Objects.equals(dependency.getGroupId(), model.getGroupId()))
			.map(Dependency::getArtifactId)
			.filter((target) -> declaredOutsideProfiles.contains(target) || !profilesByTarget.containsKey(target))
			.map((target) -> new Link(target, new TreeSet<>()));
		final Stream<Link> dashedLinks = profilesByTarget
			.entrySet()
			.stream()
			.filter((entry) -> !declaredOutsideProfiles.contains(entry.getKey()))
			.map((entry) -> new Link(entry.getKey(), entry.getValue()));
		return Stream.concat(solidLinks, dashedLinks).collect(toSet());
	}

	private boolean isInternalProfileDependency (final Dependency dependency, final Model model, final Set<String> knownModuleIds) {
		final String groupId = dependency.getGroupId();
		return knownModuleIds.contains(dependency.getArtifactId())
			&& (groupId.startsWith("${") || Objects.equals(groupId, model.getGroupId()));
	}

	public static <T> T coalesce (final T a, final T b) {
		return a != null ? a : b;
	}
}
