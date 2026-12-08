# SJ Code Studio

Offline-first Android code workspace focused on HTML, CSS, JavaScript and JSON.

## Current MVP features
- Create and keep projects in app-private local storage.
- Import ZIP projects with path-traversal protection.
- Import individual files through Android's file picker.
- Edit text files in a mobile-friendly editor.
- Tabbed file view and a combined source view.
- Copy All and Save.
- WebView preview with JavaScript enabled.
- Offline local project storage.

## Important MVP limitations
- Combined mode edits one complete HTML document. On save, the first inline `<style>` block and first inline script block (without `src`) are extracted back into `style.css` and `script.js`, keeping the common HTML/CSS/JS project synchronized. More complex documents with multiple inline blocks may need manual checking.
- Preview currently uses `index.html`, `style.css`, and `script.js`. It does not yet resolve every arbitrary relative asset path or framework build.
- No syntax highlighting, Find/Replace, Undo/Redo, project export, PDF/Excel generation, or dedicated full-screen editor/preview controls yet. These are planned next milestones, not claimed as implemented.
- WebView is not a desktop browser and cannot run native Android projects, Node.js servers, or arbitrary build tools.
- Release APK is signed with the standard debug key for personal installation/testing. Do not publish this signing setup to Play Store.

## Build
GitHub Actions workflow: `.github/workflows/android.yml`
It builds `assembleRelease` using JDK 17 and Gradle 8.9.
