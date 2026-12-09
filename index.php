<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Verifica firma digitale</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.9/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-yEPZ7jP9S0QKiUQ0m3jjsO4ProIW7wvR9gXkI7JOGa2XVsw53Yke2bsdkBbjmmiX" crossorigin="anonymous">
</head>
<body>
    <div class="container">
        <h1>Verifica firma digitale</h1>
        <form method="post" enctype="multipart/form-data">
            <div>
                <label for="doc" class="form-label">Documento firmato</label>
                <input id="doc" name="doc" type="file" class="form-control">
            </div>
            <div>
                <label for="ignore" class="from-check-label">Ignora output precedente</label>
                <input id="ignore" name="ignore" type="checkbox" class="form-check-input" checked>
            </div>
            <div class="mt-1">
                <button id="engage" name="engage" type="submit" class="btn btn-primary">Controlla</button>
            </div>
        </form>
<?php
$conf=parse_ini_file(__DIR__.'/config.ini');
if ($conf===false) echo '<div class="mt-3 alert alert-danger">Manca il file di configurazione!</div>';
define('CMD',$conf['java'].' -jar '.__DIR__.'/target/dss-php-bridge-1.0.0.jar ');
function recurse(SimpleXMLElement $x,int $level=0)
{
    echo str_repeat('    ',$level)."<b>{$x->getName()}: </b>";
    if ($x->count()>0) {
        echo PHP_EOL;
        foreach ($x->children() as $child) {
            recurse($child,$level+1);
        }
    } else {
        $class=match($x->getName()) {
            'Warning'=>'text-bg-warning',
            'Error'=>'text-bg-danger',
            default=>''
        };
        echo "<span class=\"{$class}\">{$x}</span>\n";
    }
}
function report(object $x)
{
    $f=new IntlDateFormatter('it',IntlDateFormatter::LONG,IntlDateFormatter::LONG);
    echo "<div><b>Status:</b> {$x->status}</div>";
    echo "<div><b>File:</b> {$x->file}</div>";
    $xml=new SimpleXMLElement($x->simpleReport);
    printf(
        '<div><b>Verifica firma:</b> <span class="%s">%s</span></div>',
        $xml->Signature->Indication=='TOTAL_PASSED'? 'text-bg-success': 'text-bg-warning',
        $xml->Signature->Indication
    );
    $dateTime=new DateTimeImmutable($xml->Signature->SigningTime);
    echo '<div><b>Data della firma:</b> '.$f->format($dateTime).'</div>';
    echo "<div><b>Firmato da:</b> {$xml->Signature->SignedBy}</div>";
    echo '<pre class="mt-3">';
    recurse($xml);
    /*
    $xml=new SimpleXMLElement($x->detailedReport);
    recurse($xml);
    $xml=new SimpleXMLElement($x->diagnosticData);
    recurse($xml);
    */
    echo "</pre>\n";
}
if (file_exists('output.json') && !isset($_POST['ignore'])) {
    $out=file_get_contents('output.json');
    $obj=json_decode($out);
    report($obj);
} elseif (isset($_POST['engage']) && $_FILES['doc']['error']==UPLOAD_ERR_OK) {
    echo "<div><b>Nome orig. del file:</b> {$_FILES['doc']['name']}</div>";
    $descr=[
        1=>['pipe','w'],
        2=>['file',__DIR__.'/errors.log','w']
    ];
    set_time_limit(180);
    $start=microtime(true);
    $p=proc_open(CMD.$_FILES['doc']['tmp_name'],$descr,$pipes);
    $end=microtime(true);
    $out=stream_get_contents($pipes[1]);
    fclose($pipes[1]);
    proc_close($p);
    $obj=json_decode($out);
    report($obj);
    printf('<div class="alert alert-primary">Tempo d\'elaborazione: %f sec</div>',$end-$start);
}
?>
    </div>
    <script src="https://cdn.jsdelivr.net/npm/bootstrap@5.3.9/dist/js/bootstrap.bundle.min.js" integrity="sha384-WyOxWvTyr1QaMPfiPJSv76iReVthorl5uWlFtZPyK0IEB0hGzo9y5Bp9mYanr8Bu" crossorigin="anonymous"></script>
</body>
</html>
