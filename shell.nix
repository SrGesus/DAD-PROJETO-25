{
  pkgs ? import <nixpkgs> { },
}:
let
  stdenv = pkgs.stdenv;
in
pkgs.mkShell {
  name = "java-dev-env";

  buildInputs = with pkgs; [
    jdk23
    maven
    protobuf_29
    steam-run

    # VSCode
    (vscode-with-extensions.override {
      # When the extension is already available in the default extensions set.
      vscodeExtensions = with vscode-extensions; [
        vscjava.vscode-java-pack
        vscjava.vscode-maven
        redhat.java
        jnoortheen.nix-ide
      ];
    })
  ];

  shellHook = ''
    echo "Java dev environment ready!

    JDK:
    $(java --version)

    Maven:
    $(mvn --version)
    "
  '';
}
