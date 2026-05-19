#!/bin/bash
set -euo pipefail

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
BOLD='\033[1m'
NC='\033[0m' # No Color

# Helper functions
print_header() {
    echo -e "${BLUE}================================${NC}"
    echo -e "${BLUE}$1${NC}"
    echo -e "${BLUE}================================${NC}"
    echo
}

print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

print_error() {
    echo -e "${RED}✗ $1${NC}"
}

print_info() {
    echo -e "${YELLOW}ℹ $1${NC}"
}

# Sanitize string to alphanumeric + underscore only
sanitize_slug() {
    local input="$1"
    # Remove spaces, convert to lowercase, keep only alphanumeric and underscore
    echo "$input" | tr '[:upper:]' '[:lower:]' | tr -d ' ' | sed 's/[^a-z0-9_]//g'
}

# Sanitize string for Java package names (alphanumeric + dots only, no leading digits in segments)
sanitize_package() {
    local input="$1"
    # Remove spaces, convert to lowercase, keep only alphanumeric and dots
    local cleaned=$(echo "$input" | tr '[:upper:]' '[:lower:]' | tr -d ' ' | sed 's/[^a-z0-9.]//g')

    # Validate that no segment starts with a digit
    if echo "$cleaned" | grep -qE '(^[0-9]|\.[0-9])'; then
        print_error "Package segments cannot start with digits"
        return 1
    fi

    echo "$cleaned"
}

# Validate input is not empty
validate_not_empty() {
    local value="$1"
    local field_name="$2"

    if [ -z "$value" ]; then
        print_error "$field_name cannot be empty"
        return 1
    fi
    return 0
}

# Parse arguments
NON_INTERACTIVE=false
ARG_PROJECT_NAME=""
ARG_PROJECT_SLUG=""
ARG_BASE_PACKAGE_SUFFIX=""
VALUES_FILE=""

while [[ $# -gt 0 ]]; do
    case "$1" in
        --name)
            ARG_PROJECT_NAME="$2"
            NON_INTERACTIVE=true
            shift 2
            ;;
        --values)
            VALUES_FILE="$2"
            shift 2
            ;;
        *)
            print_error "Unknown argument: $1"
            echo "Usage: $0 [--name \"Project Name\"] [--values <file>]"
            echo "  --name    Project name; enables non-interactive mode (all other values use defaults)"
            echo "  --values  Load saved values from file (e.g. .template-values); enables non-interactive mode"
            exit 1
            ;;
    esac
done

# Load values file if provided
if [ -n "$VALUES_FILE" ]; then
    if [ ! -f "$VALUES_FILE" ]; then
        print_error "Values file not found: $VALUES_FILE"
        exit 1
    fi
    source "$VALUES_FILE"
    NON_INTERACTIVE=true
    ARG_PROJECT_NAME="${TEMPLATE_PROJECT_NAME:-$ARG_PROJECT_NAME}"
    ARG_PROJECT_SLUG="${TEMPLATE_PROJECT_SLUG:-}"
    ARG_BASE_PACKAGE_SUFFIX="${TEMPLATE_BASE_PACKAGE_SUFFIX:-}"
fi

# Main script
print_header "Project Initialization"

if $NON_INTERACTIVE; then
    print_info "Non-interactive mode: using defaults for all values except project name."
else
    echo "This script will initialize your new project from the template."
    echo "Please provide the following information:"
fi
echo

# 1. Project Name
if $NON_INTERACTIVE; then
    PROJECT_NAME="$ARG_PROJECT_NAME"
    if ! validate_not_empty "$PROJECT_NAME" "Project name"; then
        exit 1
    fi
else
    while true; do
        read -p "$(echo -e "${BOLD}Project name:${NC} ")" PROJECT_NAME
        if validate_not_empty "$PROJECT_NAME" "Project name"; then
            break
        fi
    done
fi
print_success "Project name: $PROJECT_NAME"
echo

# 2. Project Slug
DEFAULT_SLUG=$(sanitize_slug "$PROJECT_NAME")
echo -e "${BOLD}Project slug${NC} is used for Docker stack names, service names, etc."
echo -e "Default (derived from project name): ${YELLOW}$DEFAULT_SLUG${NC}"
if $NON_INTERACTIVE; then
    if [ -n "$ARG_PROJECT_SLUG" ]; then
        PROJECT_SLUG="$ARG_PROJECT_SLUG"
    else
        PROJECT_SLUG="$DEFAULT_SLUG"
    fi
else
    read -p "$(echo -e "${BOLD}Project slug${NC} [press Enter to accept default]: ")" PROJECT_SLUG_INPUT
    if [ -z "$PROJECT_SLUG_INPUT" ]; then
        PROJECT_SLUG="$DEFAULT_SLUG"
    else
        PROJECT_SLUG=$(sanitize_slug "$PROJECT_SLUG_INPUT")
    fi
fi

if ! validate_not_empty "$PROJECT_SLUG" "Project slug"; then
    print_error "Project slug became empty after sanitization. Please use only alphanumeric characters or underscores."
    exit 1
fi
print_success "Project slug: $PROJECT_SLUG"
echo

# 3. Base Package Suffix
DEFAULT_PACKAGE=$(sanitize_package "$PROJECT_SLUG" | tr '-' '.')
echo -e "${BOLD}Base package suffix${NC} will be appended to 'de.chrgroth.' to form the root package."
echo -e "Default (derived from project slug): ${YELLOW}$DEFAULT_PACKAGE${NC}"
if $NON_INTERACTIVE; then
    if [ -n "$ARG_BASE_PACKAGE_SUFFIX" ]; then
        BASE_PACKAGE_SUFFIX="$ARG_BASE_PACKAGE_SUFFIX"
    else
        BASE_PACKAGE_SUFFIX="$DEFAULT_PACKAGE"
    fi
else
    read -p "$(echo -e "${BOLD}Base package suffix${NC} [press Enter to accept default]: ")" PACKAGE_INPUT
    if [ -z "$PACKAGE_INPUT" ]; then
        BASE_PACKAGE_SUFFIX="$DEFAULT_PACKAGE"
    else
        BASE_PACKAGE_SUFFIX=$(sanitize_package "$PACKAGE_INPUT")
        if [ $? -ne 0 ]; then
            print_error "Invalid package name. Please use only lowercase letters, numbers, and dots. Segments cannot start with digits."
            exit 1
        fi
    fi
fi

if ! validate_not_empty "$BASE_PACKAGE_SUFFIX" "Base package suffix"; then
    print_error "Base package suffix became empty after sanitization."
    exit 1
fi

FULL_PACKAGE="de.chrgroth.$BASE_PACKAGE_SUFFIX"
print_success "Base package: $FULL_PACKAGE"
echo

# Summary
print_header "Configuration Summary"
echo -e "${BOLD}Project Name:${NC}  ${YELLOW}$PROJECT_NAME${NC}"
echo -e "${BOLD}Project Slug:${NC}  ${YELLOW}$PROJECT_SLUG${NC}"
echo -e "${BOLD}Base Package:${NC}  ${YELLOW}$FULL_PACKAGE${NC}"
echo

print_info "Configuration collected successfully!"
echo

# Replace placeholders
print_header "Replacing Placeholders"

grep -rl \
    "__PROJECT_SLUG__\|__PROJECT_NAME__\|__BASE_PACKAGE__" \
    --exclude-dir=".git" --exclude-dir="build" --exclude-dir=".gradle" \
    --exclude="init-project.sh" \
    . \
  | xargs -r sed -i \
      -e "s|__PROJECT_SLUG__|$PROJECT_SLUG|g" \
      -e "s|__PROJECT_NAME__|$PROJECT_NAME|g" \
      -e "s|__BASE_PACKAGE__|$FULL_PACKAGE|g"

print_success "All placeholders replaced"
echo

# Save template values for future upgrades
print_header "Saving Template Values"
cat > .template-values <<EOF
TEMPLATE_PROJECT_NAME="$PROJECT_NAME"
TEMPLATE_PROJECT_SLUG="$PROJECT_SLUG"
TEMPLATE_BASE_PACKAGE_SUFFIX="$BASE_PACKAGE_SUFFIX"
EOF
print_success ".template-values saved — keep this file to re-initialize after a template upgrade"
print_info "To upgrade: copy new template files over the project, then run: ./init-project.sh --values .template-values"
echo

# Git Operations
print_header "Git Operations"
echo "What would you like to do with the changes?"
echo "  1) Done   — leave changes uncommitted and exit"
echo "  2) Commit — stage all changes and create initial commit, then remove init-project.sh"
echo "  3) Revert — undo all changes made by this script (git restore)"
echo
read -p "Choice [1/2/3]: " GIT_CHOICE

case "$GIT_CHOICE" in
    1)
        print_info "Changes left uncommitted. Run 'git status' to review."
        ;;
    2)
        git add -A
        git commit -m "chore: initialize from template ($PROJECT_SLUG)"
        print_success "Initial commit created"
        ;;
    3)
        git restore .
        print_success "All changes reverted"
        exit 0
        ;;
    *)
        print_error "Invalid choice '$GIT_CHOICE' — leaving changes uncommitted."
        ;;
esac
echo

print_header "Manual Tasks"
echo "Infrastructure Setup:"
echo "  [ ] Grafana Cloud: grafana.com > My Account > Create Stack"
echo "        Stack name / slug:  $PROJECT_SLUG"
echo "        Stack URL:          https://$grafana.example.org"
echo "        → Prometheus:       Details > Metrics (URL + numeric username → GRAFANA_CLOUD_METRICS_URL / USERNAME)"
echo "        → Loki:             Details > Logs (URL + numeric username → GRAFANA_CLOUD_LOGS_URL / USERNAME)"
echo "        → SA Token:         Home > Administration > Users and access > Service accounts → GRAFANA_CLOUD_SA_TOKEN / GRAFANA_CLOUD_METRICS_API_KEY / GRAFANA_CLOUD_LOGS_API_KEY"
echo "  [ ] MongoDB Atlas: Create cluster"
echo "        Database:           $PROJECT_SLUG"
echo "        User:               $PROJECT_SLUG  (readWrite on '$PROJECT_SLUG')"
echo "        → Connection string: mongodb+srv://$PROJECT_SLUG:<password>@<cluster>.mongodb.net/$PROJECT_SLUG → MONGODB_CONNECTION_STRING"
echo "  [ ] DNS: Create A/CNAME record pointing to your Server"
echo
echo "Repository Secrets (GitHub Settings > Secrets > Actions):"
echo "  [ ] APP_TOKEN_ENCRYPTION_KEY    — random 32-byte base64 key"
echo "  [ ] MONGODB_CONNECTION_STRING   — Atlas connection string for DB '$PROJECT_SLUG'"
echo "  [ ] SSH_HOST                    — Server IP or hostname"
echo "  [ ] SSH_USER                    — deploy user on Server"
echo "  [ ] SSH_PRIVATE_KEY             — private key for deploy user"
echo "  [ ] TRAEFIK_ROUTER_RULE         — e.g. Host(\`$PROJECT_SLUG.example.com\`)"
echo "  [ ] SLACK_WEBHOOK_URL           — (optional) Slack incoming webhook"
echo "  [ ] GHCR_PAT                    — GitHub PAT with read:packages scope"
echo "  [ ] GRAFANA_CLOUD_METRICS_URL / USERNAME / API_KEY"
echo "  [ ] GRAFANA_CLOUD_LOGS_URL / USERNAME / API_KEY"
echo
echo "Agent Secrets (GitHub Settings > Secrets > Codespaces or similar):"
echo "  [ ] GHCR_PAT                    — GitHub PAT with read:packages scope"
echo
echo "Documentation:"
echo "  [ ] ARC42: Fill in project-specific sections (context diagram, deployment view)"
echo "  [ ] Backlog: Create issues"
echo
print_info "Done."
