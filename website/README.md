# Coax website

Static, responsive landing pages and a local player interface preview for Coax.

## Import into Netlify

1. In Netlify, choose **Add new site** and then **Import an existing project**.
2. Connect GitHub and select **dimmhaze/coax**.
3. Keep the base directory and build command empty. Set the publish directory to **website**.
4. Deploy the selected branch.

The repository-root netlify.toml sets the publish directory and friendly routes. This is a static site; it has no server build step or backend.

## Local preview

Open index.html in a browser, or run node server.mjs from this directory and visit http://localhost:4173.

The player preview supports local navigation and search over sample content. It does not connect to YouTube Music or stream audio. The privacy and terms pages are drafts; review and replace them before presenting them as final policies.

## Brand assets

The assets/brand directory contains the supplied icon and wordmark variants for light and dark backgrounds. The site uses the purple icon at assets/brand.svg, the purple banner in the hero and the social card in the product section and sharing metadata.
