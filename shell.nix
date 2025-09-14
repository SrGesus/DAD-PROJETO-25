{
  pkgs ? import <nixpkgs> { },
}:
pkgs.mkShell {
  name = "java-dev-env";

  buildInputs = with pkgs; [
    jdk23
    maven
    protobuf_29
    tmux

    jetbrains.idea-ultimate

    # VSCode
    (vscode-with-extensions.override {
      # When the extension is already available in the default extensions set.
      vscodeExtensions = with vscode-extensions; [
        vscjava.vscode-java-pack
        vscjava.vscode-maven
        redhat.java
        jnoortheen.nix-ide
        zxh404.vscode-proto3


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
