use std::io::Result;
use std::env;
use std::path::PathBuf;

fn main() -> Result<()> {
    // Inject vendored protoc compiler
    std::env::set_var("PROTOC", protoc_bin_vendored::protoc_bin_path().unwrap());

    // Generate prost code
    let mut prost_build = prost_build::Config::new();
    prost_build.out_dir(PathBuf::from(env::var("OUT_DIR").unwrap()));
    prost_build.compile_protos(&["proto/onegitvault.proto"], &["proto/"])?;
    Ok(())
}