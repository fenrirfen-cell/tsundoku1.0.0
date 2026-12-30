import sys; from PIL import Image
d,out,*n=sys.argv[1:]; w=460
ims=[Image.open(f'{d}/{x}.png').convert('RGB') for x in n]; ims=[i.resize((w,i.height*w//i.width)) for i in ims]
o=Image.new('RGB',((w+10)*len(ims),max(i.height for i in ims)),'#444'); [o.paste(i,(k*(w+10),0)) for k,i in enumerate(ims)]; o.save(out)
