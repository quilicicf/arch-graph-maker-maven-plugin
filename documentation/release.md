<!-- Formatted by https://github.com/quilicicf/markdown-formatter -->

# Release process

1. Write changelog

2. Update version in [pom](/pom.xml)

   ```shell
   mvn versions:set -DnewVersion=${VERSION}
   ```

3. Create a release commit

   ```shell
   git add pom.xml
   git commit --message "🚧 Prepare release ${VERSION}"
   ```

4. Create a tag

   ```shell
   git tag v${VERSION}
   ```

5. Push commit and tag

6. Switch back to dev version `0.0.0`, in a commit with message `🚧 Bump to dev version`

7. Create a release on GitHub on that tag

8. Go to <https://jitpack.io>, and click on `get it` on the new release to trigger the build

9. Test on a project with the new version
