// Template-specific values. Everything else in `buildSrc` is shared verbatim with the other
// NeoTamia templates, so keep this file to literals and leave the convention scripts untouched.

/** Archive base name, and prefix of every module archive. */
const val TEMPLATE_NAME = "NTSchema"

/** Root package of the template, and Maven group of the root project. */
const val TEMPLATE_GROUP = "re.neotamia.schema"

/** POM `<name>` prefix. */
const val TEMPLATE_DISPLAY_NAME = "NTSchema"

/** POM `<description>` prefix. */
const val TEMPLATE_TITLE = "NTSchema"

/** GitHub repository used by the POM url and scm sections. */
const val TEMPLATE_REPO = "NeoTamia/NTSchema"

/** Developer id of the POM. */
const val TEMPLATE_OWNER = "NeoTamia"

// The license of the POM. This repository is GPL-3.0; a generated project that keeps another license
// changes these two values together with the `LICENSE` file, like the other template constants.

/** POM `<license>` name. */
const val TEMPLATE_LICENSE_NAME = "GNU General Public License v3.0"

/** POM `<license>` url. */
const val TEMPLATE_LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.txt"
