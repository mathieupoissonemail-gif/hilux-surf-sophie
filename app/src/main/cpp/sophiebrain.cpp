#include <jni.h>
#include "llama.h"
#include <string>
#include <vector>
#include <mutex>
struct Brain { llama_model *model; int context; int threads; llama_context *cached; std::vector<llama_token> prefix; };
static std::once_flag init;
static void fail(JNIEnv* e,const char* msg){e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),msg);}
extern "C" JNIEXPORT jlong JNICALL Java_nz_sophie_companion_LocalBrain_open(JNIEnv* e,jclass,jstring path,jint ctx,jint threads){
 std::call_once(init,[]{llama_backend_init();});
 const char* p=e->GetStringUTFChars(path,nullptr);
 if(!p)return 0;
 auto params=llama_model_default_params();params.n_gpu_layers=0;
 auto* model=llama_model_load_from_file(p,params);
 e->ReleaseStringUTFChars(path,p);
 if(!model)return 0;
 return reinterpret_cast<jlong>(new Brain{model,ctx,threads,nullptr});
}
extern "C" JNIEXPORT void JNICALL Java_nz_sophie_companion_LocalBrain_release(JNIEnv*,jclass,jlong h){
 auto* b=reinterpret_cast<Brain*>(h);if(b){if(b->cached)llama_free(b->cached);llama_model_free(b->model);delete b;}
}
extern "C" JNIEXPORT jstring JNICALL Java_nz_sophie_companion_LocalBrain_complete(JNIEnv* e,jclass,jlong h,jstring prompt,jint maxTokens,jobject callback){
 auto* b=reinterpret_cast<Brain*>(h);
 if(!b){fail(e,"Brain unavailable");return nullptr;}
 const char* p=e->GetStringUTFChars(prompt,nullptr);if(!p)return nullptr;
 std::string input(p);e->ReleaseStringUTFChars(prompt,p);
 auto* vocab=llama_model_get_vocab(b->model);
 int n=-llama_tokenize(vocab,input.data(),input.size(),nullptr,0,true,true);
 if(n<=0 || n+maxTokens>b->context){fail(e,"Conversation exceeds local context");return nullptr;}
 std::vector<llama_token> tokens(n);
 n=llama_tokenize(vocab,input.data(),input.size(),tokens.data(),tokens.size(),true,true);
 if(n<=0){fail(e,"Tokenization failed");return nullptr;}
 auto cp=llama_context_default_params();cp.n_ctx=b->context;cp.n_batch=b->context;cp.n_threads=b->threads;cp.n_threads_batch=b->threads;
 if(!b->cached)b->cached=llama_init_from_model(b->model,cp);
 auto* ctx=b->cached;
 if(!ctx){fail(e,"Cannot allocate AI context");return nullptr;}
 // Retain the common prompt prefix, but always decode at least one token for logits.
 size_t common=0;
 while(common<b->prefix.size() && common+1<tokens.size() && b->prefix[common]==tokens[common]) ++common;
 if(common==0 || !llama_kv_self_seq_rm(ctx,0,common,-1)){llama_kv_self_clear(ctx);common=0;}
 b->prefix.assign(tokens.begin(),tokens.end());
 auto* sampler=llama_sampler_chain_init(llama_sampler_chain_default_params());
 llama_sampler_chain_add(sampler,llama_sampler_init_top_k(40));
 llama_sampler_chain_add(sampler,llama_sampler_init_top_p(0.9f,1));
 llama_sampler_chain_add(sampler,llama_sampler_init_temp(0.7f));
 llama_sampler_chain_add(sampler,llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
 auto batch=llama_batch_get_one(tokens.data()+common,n-common);
 std::string out;bool error=false; size_t sent=0; jmethodID emit=callback?e->GetMethodID(e->GetObjectClass(callback),"accept","(Ljava/lang/Object;)V"):nullptr; auto flush=[&](){if(!emit||sent==out.size())return; auto s=out.substr(sent); auto a=e->NewByteArray(s.size()); e->SetByteArrayRegion(a,0,s.size(),reinterpret_cast<const jbyte*>(s.data())); e->CallVoidMethod(callback,emit,a); e->DeleteLocalRef(a); sent=out.size();};
 for(int i=0;i<maxTokens;i++){
  if(llama_decode(ctx,batch)!=0){error=true;break;}
  auto token=llama_sampler_sample(sampler,ctx,-1);
  if(llama_vocab_is_eog(vocab,token))break;
  char piece[256];int len=llama_token_to_piece(vocab,token,piece,sizeof(piece),0,false);
  if(len>0)out.append(piece,len);
  else if(len<0){std::vector<char> large(-len);len=llama_token_to_piece(vocab,token,large.data(),large.size(),0,false);if(len>0)out.append(large.data(),len);}
  if(out.size()>sent && (out.back()=='.'||out.back()=='!'||out.back()=='?'))flush(); if(e->ExceptionCheck()){error=true;break;} tokens[0]=token;batch=llama_batch_get_one(tokens.data(),1);
 }
 llama_sampler_free(sampler);
 if(error){b->prefix.clear();llama_kv_self_clear(ctx);fail(e,"Local inference failed");return nullptr;}
 flush(); if(e->ExceptionCheck())return nullptr;
 // Decode standard UTF-8 using Java rather than JNI modified UTF-8.
 jbyteArray bytes=e->NewByteArray(out.size());if(!bytes)return nullptr;
 e->SetByteArrayRegion(bytes,0,out.size(),reinterpret_cast<const jbyte*>(out.data()));
 jclass cls=e->FindClass("java/lang/String");
 jmethodID ctor=e->GetMethodID(cls,"<init>","([BLjava/lang/String;)V");
 return static_cast<jstring>(e->NewObject(cls,ctor,bytes,e->NewStringUTF("UTF-8")));
}
