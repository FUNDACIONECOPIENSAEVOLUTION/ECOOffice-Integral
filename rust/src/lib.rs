use jni::{objects::{JClass, JString}, sys::jstring, JNIEnv};

pub fn classify(name: &str) -> &'static str {
    let ext = name.rsplit('.').next().unwrap_or("").to_ascii_lowercase();
    match ext.as_str() {
        "doc"|"docx"|"odt"|"rtf" => "Documento",
        "xls"|"xlsx"|"ods"|"csv" => "Hoja de cálculo",
        "ppt"|"pptx"|"odp" => "Presentación",
        "pdf" => "PDF",
        "png"|"jpg"|"jpeg"|"webp"|"tiff" => "Imagen",
        "txt"|"md" => "Texto",
        _ => "Archivo"
    }
}
#[no_mangle]
pub extern "system" fn Java_org_ecopiensa_ecooffice_NativeCore_classify<'local>(
    mut env: JNIEnv<'local>, _class: JClass<'local>, filename: JString<'local>
) -> jstring {
    let text: String = match env.get_string(&filename) { Ok(s)=>s.into(),Err(_)=>String::new() };
    env.new_string(classify(&text)).expect("JNI string").into_raw()
}
#[cfg(test)]
mod tests {
 use super::*;
 #[test] fn types() { assert_eq!(classify("prueba.DOCX"),"Documento"); assert_eq!(classify("costos.xlsx"),"Hoja de cálculo"); assert_eq!(classify("informe.pdf"),"PDF"); }
}
