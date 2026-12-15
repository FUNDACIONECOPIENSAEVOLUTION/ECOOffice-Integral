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

/// Convert normalized signature points to a bounded, padded placement rectangle.
/// Returns [left, top, width, height] or None for invalid input.
pub fn ink_bounds(points: &[f32]) -> Option<[f32; 4]> {
    if points.len() < 2 || points.len() % 2 != 0 || points.len() > 40000 { return None; }
    let (mut x0, mut y0, mut x1, mut y1) = (1.0f32, 1.0f32, 0.0f32, 0.0f32);
    for p in points.chunks_exact(2) {
        if !p.iter().all(|v| v.is_finite() && (0.0..=1.0).contains(v)) { return None; }
        x0 = x0.min(p[0]); y0 = y0.min(p[1]); x1 = x1.max(p[0]); y1 = y1.max(p[1]);
    }
    x0 = (x0 - 0.035).max(0.0); y0 = (y0 - 0.035).max(0.0);
    x1 = (x1 + 0.035).min(1.0); y1 = (y1 + 0.035).min(1.0);
    Some([x0, y0, x1-x0, y1-y0])
}

#[no_mangle]
pub extern "system" fn Java_org_ecopiensa_ecooffice_NativeCore_inkBounds<'local>(
    env: JNIEnv<'local>, _this: jni::objects::JObject<'local>,
    points: jni::objects::JFloatArray<'local>
) -> jni::sys::jfloatArray {
    let n = match env.get_array_length(&points) { Ok(n) if (2..=40000).contains(&n) => n as usize, _ => return std::ptr::null_mut() };
    let mut data = vec![0.0f32; n];
    if env.get_float_array_region(&points, 0, &mut data).is_err() { return std::ptr::null_mut(); }
    let bounds = match ink_bounds(&data) { Some(b) => b, None => return std::ptr::null_mut() };
    let out = match env.new_float_array(4) { Ok(v) => v, Err(_) => return std::ptr::null_mut() };
    if env.set_float_array_region(&out, 0, &bounds).is_err() { return std::ptr::null_mut(); }
    out.into_raw()
}

#[cfg(test)]
mod ink_tests {
    use super::ink_bounds;
    #[test] fn bounded_crop() {
        let b = ink_bounds(&[0.2,0.3,0.8,0.7]).unwrap();
        assert!((b[0]-0.165).abs()<0.0001 && (b[2]-0.67).abs()<0.0001);
    }
    #[test] fn reject_bad_points() {
        assert!(ink_bounds(&[]).is_none());
        assert!(ink_bounds(&[f32::NAN,0.0]).is_none());
        assert!(ink_bounds(&[1.1,0.0]).is_none());
        assert!(ink_bounds(&[0.0,0.0,0.0]).is_none());
        assert!(ink_bounds(&vec![0.0;40002]).is_none());
    }
    #[test] fn edge_and_dot() {
        let b=ink_bounds(&[0.0,1.0]).unwrap();
        assert!(b[0]==0.0 && b[3]>0.0 && b[1]+b[3]<=1.00001);
    }
}

pub fn preview_pages(text: &str) -> Vec<String> {
    let mut pages=Vec::new(); let mut page=String::new(); let mut lines=0;
    for line in text.split('\n') {
        let chars: Vec<char> = line.chars().collect();
        for chunk in chars.chunks(64).chain(if chars.is_empty() { Some(&[][..]) } else { None }) {
            if lines==38 { pages.push(std::mem::take(&mut page)); lines=0; }
            if lines>0 { page.push('\n'); }
            page.extend(chunk.iter().copied()); lines+=1;
        }
    }
    if lines>0 { pages.push(page); }
    pages
}
#[no_mangle]
pub extern "system" fn Java_org_ecopiensa_ecooffice_NativeCore_paginateText<'local>(
    mut env: JNIEnv<'local>, _this: jni::objects::JObject<'local>, text: JString<'local>
) -> jni::sys::jobjectArray {
    let text: String=match env.get_string(&text) { Ok(s)=>s.into(),Err(_)=>return std::ptr::null_mut() };
    if text.len()>2_000_000 { return std::ptr::null_mut(); }
    let pages=preview_pages(&text);
    let array=match env.new_object_array(pages.len() as i32,"java/lang/String",jni::objects::JObject::null()) { Ok(a)=>a,Err(_)=>return std::ptr::null_mut() };
    for (i,p) in pages.iter().enumerate() {
        let s=match env.new_string(p) { Ok(s)=>s,Err(_)=>return std::ptr::null_mut() };
        if env.set_object_array_element(&array,i as i32,&s).is_err() { return std::ptr::null_mut(); }
        let _=env.delete_local_ref(s);
    }
    array.into_raw()
}
#[cfg(test)]
mod pagination_tests {
    use super::*;
    #[test] fn page_breaks() { assert_eq!(preview_pages(&"a\n".repeat(38)).len(),2); }
    #[test] fn unicode_preserved() { let s="á漢😀".repeat(30); assert_eq!(preview_pages(&s).join("").replace('\n',""),s); }
    #[test] fn blank() { assert_eq!(preview_pages(""),vec![String::new()]); }
}

pub fn image_placement(pw:f32,ph:f32,aspect:f32,x:f32,y:f32,width:f32)->Option<[f32;4]> {
    if ![pw,ph,aspect,x,y,width].iter().all(|v|v.is_finite()) || pw<=0.0 || ph<=0.0 || aspect<=0.0 || !(0.05..=0.9).contains(&width) || !(0.0..=1.0).contains(&x) || !(0.0..=1.0).contains(&y) {return None;}
    let w=(pw*width).min(ph*0.9*aspect);
    let h=w/aspect;
    if w<=0.0 || h<=0.0 || !h.is_finite(){return None;}
    Some([(pw-w)*x,(ph-h)*(1.0-y),w,h])
}
#[no_mangle]
pub extern "system" fn Java_org_ecopiensa_ecooffice_NativeCore_imagePlacement<'local>(
    env:JNIEnv<'local>,_this:jni::objects::JObject<'local>,pw:f32,ph:f32,aspect:f32,x:f32,y:f32,width:f32
)->jni::sys::jfloatArray {
    let b=match image_placement(pw,ph,aspect,x,y,width){Some(v)=>v,None=>return std::ptr::null_mut()};
    let arr=match env.new_float_array(4){Ok(v)=>v,Err(_)=>return std::ptr::null_mut()};
    if env.set_float_array_region(&arr,0,&b).is_err(){return std::ptr::null_mut();}
    arr.into_raw()
}
#[cfg(test)]
mod placement_tests {
    use super::*;
    #[test] fn corners(){assert_eq!(image_placement(600.,800.,2.,1.,1.,0.5),Some([300.,0.,300.,150.]));}
    #[test] fn tall_image(){let b=image_placement(600.,800.,0.1,0.,0.,0.9).unwrap();assert!(b[3]<=721. && b[1]+b[3]<=800.001);}
    #[test] fn invalid(){assert!(image_placement(600.,800.,0.,0.,0.,0.5).is_none());assert!(image_placement(600.,800.,2.,f32::NAN,0.,0.5).is_none());}
}
