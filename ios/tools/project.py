"""아이폰 앱의 Xcode 프로젝트 파일을 만든다 (맥이 없어도, 다른 도구 없이).

  python ios/tools/project.py          ios/PhotoCoach.xcodeproj 를 다시 만든다
  python ios/tools/project.py --check  지금 파일 목록과 맞는지만 본다 (Actions 에서 씀)

ios/App 에 파일을 더하거나 지우면 다시 돌리고 함께 커밋한다.
화면과 안내(Shared.framework)와 자료(build/shared/assets)는 Gradle 이 먼저 만들어 둬야 한다: docs/아이폰.md
"""
import hashlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "PhotoCoach.xcodeproj"
BUNDLE = "com.khuvdmingu.photocoach"
VERSION = "0.1.0"


def uid(key: str) -> str:
    return hashlib.md5(("photocoach/" + key).encode()).hexdigest()[:24].upper()


def q(s: str) -> str:
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'


def settings(d: dict) -> str:
    return "".join("\t\t\t\t%s = %s;\n" % (q(k) if "[" in k else k, q(v)) for k, v in sorted(d.items()))


SOURCES = sorted(p.relative_to(ROOT).as_posix() for p in (ROOT / "App").rglob("*.swift"))
SHARED = ["build/shared/assets/" + d for d in ("coach", "drawable", "scenes", "stamps")]  # 폴더째 넣는다
RESOURCES = ["App/Assets.xcassets"] + SHARED
PLAIN = ["Support/Info.plist"]
TYPES = {".swift": "sourcecode.swift", ".xcassets": "folder.assetcatalog", "": "folder", ".plist": "text.plist.xml"}

COMMON = {
    "ALWAYS_SEARCH_USER_PATHS": "NO",
    "CLANG_ENABLE_MODULES": "YES",
    "CLANG_ENABLE_OBJC_ARC": "YES",
    "ENABLE_USER_SCRIPT_SANDBOXING": "NO",
    "IPHONEOS_DEPLOYMENT_TARGET": "18.0",
    "SDKROOT": "iphoneos",
    "SWIFT_VERSION": "5.0",
}
DEBUG = dict(COMMON, DEBUG_INFORMATION_FORMAT="dwarf", ENABLE_TESTABILITY="YES", GCC_OPTIMIZATION_LEVEL="0", ONLY_ACTIVE_ARCH="YES",
             SWIFT_ACTIVE_COMPILATION_CONDITIONS="DEBUG", SWIFT_OPTIMIZATION_LEVEL="-Onone")
RELEASE = dict(COMMON, SWIFT_COMPILATION_MODE="wholemodule", SWIFT_OPTIMIZATION_LEVEL="-O", VALIDATE_PRODUCT="YES")
TARGET = {
    "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon",
    "CODE_SIGN_STYLE": "Automatic",
    "CURRENT_PROJECT_VERSION": "1",
    "FRAMEWORK_SEARCH_PATHS[sdk=iphoneos*]": "$(inherited) $(SRCROOT)/build/bin/iosArm64/releaseFramework",
    "FRAMEWORK_SEARCH_PATHS[sdk=iphonesimulator*]": "$(inherited) $(SRCROOT)/build/bin/iosSimulatorArm64/debugFramework",
    "GENERATE_INFOPLIST_FILE": "NO",
    "INFOPLIST_FILE": "Support/Info.plist",
    "LD_RUNPATH_SEARCH_PATHS": "$(inherited) @executable_path/Frameworks",
    "MARKETING_VERSION": VERSION,
    "OTHER_LDFLAGS": "$(inherited) -framework Shared -framework Metal -framework CoreText -lc++",
    "PRODUCT_BUNDLE_IDENTIFIER": BUNDLE,
    "PRODUCT_NAME": "$(TARGET_NAME)",
    "TARGETED_DEVICE_FAMILY": "1",
}


def project() -> str:
    files = SOURCES + RESOURCES + PLAIN
    o = ["// !$*UTF8*$!\n{\n\tarchiveVersion = 1;\n\tclasses = {\n\t};\n\tobjectVersion = 56;\n\tobjects = {\n"]

    def obj(key, body):
        o.append("\t\t%s = {\n%s\t\t};\n" % (uid(key), body))

    def ids(keys):
        return "(\n" + "".join("\t\t\t\t%s,\n" % uid(k) for k in keys) + "\t\t\t)"

    for f in SOURCES + RESOURCES:
        obj("build/" + f, "\t\t\tisa = PBXBuildFile;\n\t\t\tfileRef = %s;\n" % uid("file/" + f))
    for f in files:
        p = Path(f)
        obj("file/" + f, "\t\t\tisa = PBXFileReference;\n\t\t\tlastKnownFileType = %s;\n\t\t\tpath = %s;\n\t\t\tsourceTree = \"<group>\";\n" % (TYPES[p.suffix], q(p.name)))
    obj("product", "\t\t\tisa = PBXFileReference;\n\t\t\texplicitFileType = wrapper.application;\n\t\t\tincludeInIndex = 0;\n\t\t\tpath = PhotoCoach.app;\n\t\t\tsourceTree = BUILT_PRODUCTS_DIR;\n")

    # 폴더 구조 그대로
    dirs = {"": []}
    for f in files:
        parts = f.split("/")
        for i in range(1, len(parts)):
            d, up = "/".join(parts[:i]), "/".join(parts[:i - 1])
            if d not in dirs:
                dirs[d] = []
                dirs[up].append("group/" + d)
        dirs["/".join(parts[:-1])].append("file/" + f)
    dirs[""].append("group/products")
    for d, kids in dirs.items():
        name = "\t\t\tpath = %s;\n" % q(d.split("/")[-1]) if d else ""
        obj("group/" + d, "\t\t\tisa = PBXGroup;\n\t\t\tchildren = %s;\n%s\t\t\tsourceTree = \"<group>\";\n" % (ids(kids), name))
    obj("group/products", "\t\t\tisa = PBXGroup;\n\t\t\tchildren = %s;\n\t\t\tname = Products;\n\t\t\tsourceTree = \"<group>\";\n" % ids(["product"]))

    def phase(key, isa, members, extra=""):
        obj(key, "\t\t\tisa = %s;\n\t\t\tbuildActionMask = 2147483647;\n\t\t\tfiles = %s;\n%s\t\t\trunOnlyForDeploymentPostprocessing = 0;\n" % (isa, ids(members), extra))

    phase("sources", "PBXSourcesBuildPhase", ["build/" + f for f in SOURCES])
    phase("frameworks", "PBXFrameworksBuildPhase", [])
    phase("resources", "PBXResourcesBuildPhase", ["build/" + f for f in RESOURCES])

    obj("target", "\t\t\tisa = PBXNativeTarget;\n\t\t\tbuildConfigurationList = %s;\n\t\t\tbuildPhases = %s;\n\t\t\tbuildRules = (\n\t\t\t);\n\t\t\tdependencies = (\n\t\t\t);\n\t\t\tname = PhotoCoach;\n\t\t\tproductName = PhotoCoach;\n\t\t\tproductReference = %s;\n\t\t\tproductType = \"com.apple.product-type.application\";\n"
        % (uid("configs/target"), ids(["sources", "frameworks", "resources"]), uid("product")))
    obj("project", "\t\t\tisa = PBXProject;\n\t\t\tattributes = {\n\t\t\t\tBuildIndependentTargetsInParallel = 1;\n\t\t\t\tLastUpgradeCheck = 1600;\n\t\t\t};\n\t\t\tbuildConfigurationList = %s;\n\t\t\tcompatibilityVersion = \"Xcode 14.0\";\n\t\t\tdevelopmentRegion = ko;\n\t\t\thasScannedForEncodings = 0;\n\t\t\tknownRegions = (\n\t\t\t\tko,\n\t\t\t\tBase,\n\t\t\t);\n\t\t\tmainGroup = %s;\n\t\t\tproductRefGroup = %s;\n\t\t\tprojectDirPath = \"\";\n\t\t\tprojectRoot = \"\";\n\t\t\ttargets = %s;\n"
        % (uid("configs/project"), uid("group/"), uid("group/products"), ids(["target"])))
    for owner, pair in (("project", (DEBUG, RELEASE)), ("target", (TARGET, TARGET))):
        for name, st in zip(("Debug", "Release"), pair):
            obj("config/%s/%s" % (owner, name), "\t\t\tisa = XCBuildConfiguration;\n\t\t\tbuildSettings = {\n%s\t\t\t};\n\t\t\tname = %s;\n" % (settings(st), name))
        obj("configs/" + owner, "\t\t\tisa = XCConfigurationList;\n\t\t\tbuildConfigurations = %s;\n\t\t\tdefaultConfigurationIsVisible = 0;\n\t\t\tdefaultConfigurationName = Release;\n"
            % ids(["config/%s/Debug" % owner, "config/%s/Release" % owner]))
    o.append("\t};\n\trootObject = %s;\n}\n" % uid("project"))
    return "".join(o)


def scheme() -> str:
    ref = ('<BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "%s" BuildableName = "PhotoCoach.app" '
           'BlueprintName = "PhotoCoach" ReferencedContainer = "container:PhotoCoach.xcodeproj"></BuildableReference>') % uid("target")
    run = '<BuildableProductRunnable runnableDebuggingMode = "0">%s</BuildableProductRunnable>' % ref
    return """<?xml version="1.0" encoding="UTF-8"?>
<Scheme LastUpgradeVersion = "1600" version = "1.7">
   <BuildAction parallelizeBuildables = "YES" buildImplicitDependencies = "YES">
      <BuildActionEntries>
         <BuildActionEntry buildForTesting = "YES" buildForRunning = "YES" buildForProfiling = "YES" buildForArchiving = "YES" buildForAnalyzing = "YES">
            %s
         </BuildActionEntry>
      </BuildActionEntries>
   </BuildAction>
   <LaunchAction buildConfiguration = "Debug" selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB" selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB" launchStyle = "0" useCustomWorkingDirectory = "NO" ignoresPersistentStateOnLaunch = "NO" debugDocumentVersioning = "YES" debugServiceExtension = "internal" allowLocationSimulation = "YES">
      %s
   </LaunchAction>
   <ProfileAction buildConfiguration = "Release" shouldUseLaunchSchemeArgsEnv = "YES" savedToolIdentifier = "" useCustomWorkingDirectory = "NO" debugDocumentVersioning = "YES">
      %s
   </ProfileAction>
   <AnalyzeAction buildConfiguration = "Debug"></AnalyzeAction>
   <ArchiveAction buildConfiguration = "Release" revealArchiveInOrganizer = "YES"></ArchiveAction>
</Scheme>
""" % (ref, run, run)


want = {OUT / "project.pbxproj": project(), OUT / "xcshareddata/xcschemes/PhotoCoach.xcscheme": scheme()}
if "--check" in sys.argv:
    bad = [p.name for p, t in want.items() if not p.exists() or p.read_text(encoding="utf-8") != t]
    if bad:
        sys.exit("파일 목록과 안 맞아요: %s. python ios/tools/project.py 를 돌리고 커밋해 주세요." % ", ".join(bad))
    print("프로젝트 파일이 맞아요 (소스 %d개)" % len(SOURCES))
else:
    for p, t in want.items():
        p.parent.mkdir(parents=True, exist_ok=True)
        with open(p, "w", encoding="utf-8", newline="\n") as f:
            f.write(t)
    print("만들었어요: 소스 %d개" % len(SOURCES))
