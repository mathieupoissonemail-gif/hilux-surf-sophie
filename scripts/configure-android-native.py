from pathlib import Path

build_file = Path("android/app/build.gradle")
text = build_file.read_text(encoding="utf-8")

if "path file('src/main/cpp/CMakeLists.txt')" not in text:
    text = text.replace(
        "        aaptOptions {",
        """        ndk {
            abiFilters 'arm64-v8a'
        }
        externalNativeBuild {
            cmake {
                arguments '-DANDROID_STL=c++_shared'
            }
        }
        aaptOptions {""",
        1,
    )
    text = text.replace(
        "    buildTypes {",
        """    externalNativeBuild {
        cmake {
            path file('src/main/cpp/CMakeLists.txt')
            version '3.31.6'
        }
    }
    buildTypes {""",
        1,
    )

build_file.write_text(text, encoding="utf-8")
