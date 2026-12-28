let
  pkgs = import <nixpkgs> {
    config = {
      allowUnfree = true;
      android_sdk.accept_license = true;
    };
  };
  buildTools = "35.0.0";
  android = pkgs.androidenv.composeAndroidPackages {
    platformVersions = [ "37" ];
    buildToolsVersions = [ buildTools ];
  };
in
pkgs.mkShellNoCC {
  packages = [
    pkgs.jdk
    android.androidsdk
  ];

  JAVA_HOME = pkgs.jdk.home;
  ANDROID_HOME = "${android.androidsdk}/libexec/android-sdk";

  # Maven's AAPT2 binary expects the standard Linux dynamic linker.
  shellHook = ''
    export GRADLE_OPTS="$GRADLE_OPTS -Dorg.gradle.project.android.aapt2FromMavenOverride=$ANDROID_HOME/build-tools/${buildTools}/aapt2"
  '';
}
