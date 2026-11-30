#!/usr/bin/env bash
# 验证 release 打包在缺少上架信息或签名时失败，且 lint / debug 不挂这些检查。
# 不使用真实密钥。临时文件只在 /tmp，结束时删除，不会写入仓库。
set -euo pipefail

cd "$(dirname "$0")/.."

unset RELEASE_STORE_FILE RELEASE_STORE_PASSWORD RELEASE_KEY_ALIAS RELEASE_KEY_PASSWORD \
  DEVELOPER_NAME CONTACT_EMAIL ICP_FILING_NO MAP_REVIEW_NO || true

fail() {
  echo "断言失败: $*" >&2
  exit 1
}

run_expect_fail() {
  local log=$1
  shift
  set +e
  "$@" >"$log" 2>&1
  local code=$?
  set -e
  echo "========== $* =========="
  echo "exit=$code"
  cat "$log"
  if [[ "$code" -eq 0 ]]; then
    fail "预期失败，但命令成功"
  fi
}

run_expect_ok() {
  local log=$1
  shift
  set +e
  "$@" >"$log" 2>&1
  local code=$?
  set -e
  echo "========== $* =========="
  echo "exit=$code"
  cat "$log"
  if [[ "$code" -ne 0 ]]; then
    fail "预期成功，但退出码是 $code"
  fi
}

assert_contains() {
  local log=$1
  local text=$2
  if ! grep -F -- "$text" "$log" >/dev/null; then
    fail "输出中没有：$text"
  fi
}

assert_not_contains() {
  local log=$1
  local text=$2
  if grep -F -- "$text" "$log" >/dev/null; then
    fail "输出中不应出现：$text"
  fi
}

gradle=(./gradlew --console=plain)
log_dir=$(mktemp -d)
tmp_store=""
cleanup() {
  rm -f "$tmp_store"
  rm -rf "$log_dir"
}
trap cleanup EXIT

rm -rf app/build/outputs/apk/release app/build/outputs/bundle/release

listing_log="$log_dir/listing.txt"
run_expect_fail "$listing_log" "${gradle[@]}" :app:checkReleaseStoreListing
assert_contains "$listing_log" "上架必填信息未配置完整"
assert_contains "$listing_log" "DEVELOPER_NAME 仍是默认占位值"
assert_contains "$listing_log" "台风眼开发者"
assert_contains "$listing_log" "CONTACT_EMAIL 为空"
assert_contains "$listing_log" "ICP_FILING_NO 为空"
assert_contains "$listing_log" "MAP_REVIEW_NO 为空"

signing_log="$log_dir/signing.txt"
run_expect_fail "$signing_log" "${gradle[@]}" :app:checkReleaseSigning
assert_contains "$signing_log" "发布签名未配置完整"
assert_contains "$signing_log" "不会改用 debug 签名"
assert_contains "$signing_log" "RELEASE_STORE_FILE 未设置，且项目根目录没有 release.keystore"
assert_contains "$signing_log" "RELEASE_STORE_PASSWORD 为空"
assert_contains "$signing_log" "RELEASE_KEY_ALIAS 为空"
assert_contains "$signing_log" "RELEASE_KEY_PASSWORD 为空"
assert_contains "$signing_log" "不要写入仓库"

# 密钥库文件在，但三项里有一项为空。不需要真实密钥。
tmp_store=$(mktemp)
empty_password_log="$log_dir/empty-password.txt"
run_expect_fail "$empty_password_log" \
  env RELEASE_STORE_FILE="$tmp_store" \
    RELEASE_STORE_PASSWORD=not-a-real-store-password \
    RELEASE_KEY_ALIAS=not-a-real-alias \
  "${gradle[@]}" :app:checkReleaseSigning --no-configuration-cache --rerun-tasks
assert_contains "$empty_password_log" "RELEASE_KEY_PASSWORD 为空"
assert_not_contains "$empty_password_log" "RELEASE_STORE_PASSWORD 为空"
assert_not_contains "$empty_password_log" "RELEASE_KEY_ALIAS 为空"
assert_not_contains "$empty_password_log" "没有 release.keystore"
rm -f "$tmp_store"
tmp_store=""

placeholder_log="$log_dir/placeholder.txt"
run_expect_fail "$placeholder_log" \
  env DEVELOPER_NAME=台风眼开发者 \
    CONTACT_EMAIL=not-a-real-contact@example.com \
    ICP_FILING_NO=NOT-A-REAL-FILING \
    MAP_REVIEW_NO=NOT-A-REAL-REVIEW \
  "${gradle[@]}" :app:checkReleaseStoreListing --no-configuration-cache --rerun-tasks
assert_contains "$placeholder_log" "DEVELOPER_NAME 仍是默认占位值"
assert_contains "$placeholder_log" "台风眼开发者"
assert_not_contains "$placeholder_log" "CONTACT_EMAIL 为空"
assert_not_contains "$placeholder_log" "ICP_FILING_NO 为空"
assert_not_contains "$placeholder_log" "MAP_REVIEW_NO 为空"

# 四项上架信息和签名都是临时假值时，检查任务本身应通过。仍不打 release 包。
# mktemp 会先留下空文件，keytool 拒绝往已存在的空文件里写，所以先删掉路径。
ready_store=$(mktemp)
tmp_store=$ready_store
rm -f "$ready_store"
if ! keytool -genkeypair -keystore "$ready_store" -storetype PKCS12 \
  -storepass not-a-real-store-password -keypass not-a-real-key-password \
  -alias not-a-real-alias -keyalg RSA -keysize 2048 -validity 1 \
  -dname "CN=Not A Real Signer, OU=CI, O=CI, L=CI, ST=CI, C=CN" >"$log_dir/keytool.txt" 2>&1; then
  cat "$log_dir/keytool.txt"
  fail "无法生成临时密钥库"
fi
ready_log="$log_dir/ready.txt"
# 这些任务只有挂上 signingConfig 之后 AGP 才会注册。用临时密钥库做 dry-run，不打 release 包。
signed_plan="$log_dir/signed-plan.txt"
run_expect_ok "$ready_log" \
  env RELEASE_STORE_FILE="$ready_store" \
    RELEASE_STORE_PASSWORD=not-a-real-store-password \
    RELEASE_KEY_ALIAS=not-a-real-alias \
    RELEASE_KEY_PASSWORD=not-a-real-key-password \
    DEVELOPER_NAME=not-a-real-developer \
    CONTACT_EMAIL=not-a-real-contact@example.com \
    ICP_FILING_NO=NOT-A-REAL-FILING \
    MAP_REVIEW_NO=NOT-A-REAL-REVIEW \
  "${gradle[@]}" :app:checkReleaseStoreListing :app:checkReleaseSigning \
    --no-configuration-cache --rerun-tasks
run_expect_ok "$signed_plan" \
  env RELEASE_STORE_FILE="$ready_store" \
    RELEASE_STORE_PASSWORD=not-a-real-store-password \
    RELEASE_KEY_ALIAS=not-a-real-alias \
    RELEASE_KEY_PASSWORD=not-a-real-key-password \
    DEVELOPER_NAME=not-a-real-developer \
    CONTACT_EMAIL=not-a-real-contact@example.com \
    ICP_FILING_NO=NOT-A-REAL-FILING \
    MAP_REVIEW_NO=NOT-A-REAL-REVIEW \
  "${gradle[@]}" :app:installRelease :app:packageReleaseUniversalApk :app:makeApkFromBundleForRelease :app:validateSigningRelease \
    --dry-run --no-configuration-cache
for task in checkReleaseStoreListing checkReleaseSigning installRelease packageReleaseUniversalApk makeApkFromBundleForRelease validateSigningRelease; do
  assert_contains "$signed_plan" ":app:$task"
done
rm -f "$ready_store"
tmp_store=""

packaging_plan="$log_dir/packaging-plan.txt"
run_expect_ok "$packaging_plan" \
  "${gradle[@]}" :app:assembleRelease :app:bundleRelease --dry-run
for task in checkReleaseStoreListing checkReleaseSigning packageRelease packageReleaseBundle signReleaseBundle assembleRelease bundleRelease; do
  assert_contains "$packaging_plan" ":app:$task"
done

# 缺签名时这些任务仍然存在，直接点名也必须先跑两项检查。
for task in packageRelease signReleaseBundle; do
  plan="$log_dir/plan-${task}.txt"
  run_expect_ok "$plan" "${gradle[@]}" ":app:$task" --dry-run
  assert_contains "$plan" ":app:checkReleaseStoreListing"
  assert_contains "$plan" ":app:checkReleaseSigning"
done

# AGP 9 只注册了 testDebugUnitTest，没有 testReleaseUnitTest。
# lint、编译、清单这些 release 变体，以及 debug 任务，都不能被检查拖红。
for excluded in lintRelease lintVitalRelease compileReleaseKotlin processReleaseManifestForPackage assembleDebug testDebugUnitTest; do
  excluded_plan="$log_dir/plan-${excluded}.txt"
  run_expect_ok "$excluded_plan" "${gradle[@]}" ":app:$excluded" --dry-run
  assert_not_contains "$excluded_plan" "checkReleaseStoreListing"
  assert_not_contains "$excluded_plan" "checkReleaseSigning"
done

assemble_log="$log_dir/assemble.txt"
run_expect_fail "$assemble_log" "${gradle[@]}" :app:assembleRelease :app:bundleRelease
assert_contains "$assemble_log" "BUILD FAILED"
if grep -F "上架必填信息未配置完整" "$assemble_log" >/dev/null \
  || grep -F "发布签名未配置完整" "$assemble_log" >/dev/null; then
  :
else
  fail "assembleRelease / bundleRelease 的失败信息里没有上架或签名检查"
fi
if compgen -G "app/build/outputs/apk/release/*.apk" >/dev/null \
  || compgen -G "app/build/outputs/bundle/release/*.aab" >/dev/null; then
  fail "缺少签名或上架信息时不应生成 release apk / aab"
fi

echo "release 打包守卫验证通过"
